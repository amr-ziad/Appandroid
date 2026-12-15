package com.example.webrtccall.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.webrtccall.BuildConfig
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.AudioOutputRoute
import com.example.webrtccall.model.CallChatMessage
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.IncomingCallInfo
import com.example.webrtccall.model.NetworkQuality
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.service.CallActionBus
import com.example.webrtccall.service.CallActionEvent
import com.example.webrtccall.service.CallForegroundService
import com.example.webrtccall.service.CallNotificationManager
import com.example.webrtccall.service.CallProximityManager
import com.example.webrtccall.service.CallTonePlayer
import com.example.webrtccall.service.NetworkMonitor
import com.example.webrtccall.signaling.SignalingClient
import com.example.webrtccall.webrtc.WebRtcClient
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.UUID

class CallViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val storage = CallStorage(appContext)
    private val proximityManager = CallProximityManager(appContext)
    private val tonePlayer = CallTonePlayer()

    private val _uiState = MutableStateFlow(
        CallUiState(
            localUserId = storage.getUserId(),
            localUserName = storage.getUserName(),
            serverUrl = storage.getServerUrl(),
            callHistory = storage.loadCallHistory(),
            isFcmReady = storage.getFcmToken() != null
        )
    )
    val uiState: StateFlow<CallUiState> = _uiState.asStateFlow()

    private var signalingClient: SignalingClient? = null
    private var timerJob: Job? = null
    private var statsJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private val pendingIceCandidates = Collections.synchronizedList(mutableListOf<IceCandidate>())

    @Volatile
    private var hasRemoteDescription = false

    private var currentCallDirection: CallDirection? = null
    private var isDemoCall = false
    private var isCallerSide = false
    private var pendingAcceptCall: IncomingCallInfo? = null

    private val networkMonitor = NetworkMonitor(appContext) {
        val state = _uiState.value
        if (!isDemoCall && state.phase == CallPhase.CONNECTED && isCallerSide) {
            triggerIceRestart()
        }
    }

    val webRtcClient: WebRtcClient = WebRtcClient(
        context = appContext,
        listener = object : WebRtcClient.Listener {
            override fun onLocalIceCandidate(candidate: IceCandidate) {
                val state = _uiState.value
                val targetId = state.remoteUserId ?: return
                val callId = state.callId ?: return
                signalingClient?.sendIceCandidate(targetId, callId, candidate)
            }

            override fun onRemoteVideoTrack(videoTrack: VideoTrack) {
                // SurfaceViewRenderer sink is attached inside WebRtcClient
            }

            override fun onIceConnectionStateChanged(state: PeerConnection.IceConnectionState) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        tonePlayer.stop()
                        ringTimeoutJob?.cancel()
                        _uiState.update {
                            it.copy(
                                phase = CallPhase.CONNECTED,
                                connectionQualityLabel = "ممتاز • HD",
                                statusMessage = null
                            )
                        }
                        startCallTimer()
                        startStatsMonitor()
                        networkMonitor.start()
                        updateProximityState()
                    }
                    PeerConnection.IceConnectionState.CHECKING -> {
                        _uiState.update { it.copy(connectionQualityLabel = "جارٍ التفاوض...") }
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _uiState.update {
                            it.copy(
                                networkQuality = NetworkQuality.POOR,
                                connectionQualityLabel = "إعادة اتصال...",
                                statusMessage = "جارٍ استعادة الاتصال..."
                            )
                        }
                        if (isCallerSide && !isDemoCall) {
                            triggerIceRestart()
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _uiState.update {
                            it.copy(
                                networkQuality = NetworkQuality.FAIR,
                                connectionQualityLabel = "شبكة ضعيفة...",
                                statusMessage = "جارٍ إعادة الاتصال..."
                            )
                        }
                    }
                    else -> Unit
                }
            }

            override fun onChatMessageReceived(message: String) {
                val state = _uiState.value
                val incoming = CallChatMessage(
                    id = UUID.randomUUID().toString(),
                    senderName = state.remoteUserName.ifBlank { "المتصل" },
                    text = message,
                    isFromMe = false
                )
                _uiState.update {
                    it.copy(
                        chatMessages = it.chatMessages + incoming,
                        unreadChatCount = if (it.isChatOpen) 0 else it.unreadChatCount + 1
                    )
                }
            }

            override fun onSecurityCodeVerified(code: String) {
                _uiState.update { it.copy(securityCode = code) }
            }
        }
    )

    init {
        fetchFcmTokenIfAvailable()
        CallActionBus.setListener { event ->
            when (event) {
                is CallActionEvent.Reject -> rejectIncomingCall(event.callId, event.callerId)
                CallActionEvent.EndCall -> endCall()
                is CallActionEvent.FcmTokenRefreshed -> {
                    _uiState.update { it.copy(isFcmReady = true) }
                    val userId = _uiState.value.localUserId
                    if (userId.isNotBlank()) {
                        signalingClient?.sendFcmTokenUpdate(userId, event.token)
                    }
                }
            }
        }
    }

    private fun fetchFcmTokenIfAvailable() {
        runCatching {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { token ->
                        if (!token.isNullOrBlank()) {
                            storage.saveFcmToken(token)
                            _uiState.update { it.copy(isFcmReady = true) }
                            val userId = _uiState.value.localUserId
                            if (userId.isNotBlank()) {
                                signalingClient?.sendFcmTokenUpdate(userId, token)
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Failed to fetch FCM token", e)
                    }
            }
        }
    }

    private fun fetchIceServers(serverUrl: String, userId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val base = serverUrl.trimEnd('/')
                val conn = (URL("$base/ice-servers?userId=$userId").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val responseText = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(responseText)
                val arr = json.optJSONArray("iceServers") ?: return@runCatching
                val servers = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val url = obj.optString("urls")
                        if (url.isBlank()) continue
                        val builder = PeerConnection.IceServer.builder(url)
                        val username = obj.optString("username")
                        val credential = obj.optString("credential")
                        if (username.isNotBlank()) builder.setUsername(username)
                        if (credential.isNotBlank()) builder.setPassword(credential)
                        add(builder.createIceServer())
                    }
                }
                webRtcClient.updateIceServers(servers)
                val turnEnabled = json.optBoolean("turnEnabled", false)
                _uiState.update { it.copy(isTurnEnabled = turnEnabled) }
            }.onFailure { e ->
                Log.w(TAG, "Could not fetch /ice-servers, using default STUN", e)
            }
        }
    }

    private suspend fun fetchAuthTokenIfEnabled(serverUrl: String, userId: String, userName: String): String? {
        return runCatching {
            val base = serverUrl.trimEnd('/')
            val conn = (URL("$base/api/auth/token").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4000
                readTimeout = 4000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().apply {
                put("userId", userId)
                put("name", userName)
            }.toString()
            conn.outputStream.use { it.write(body.toByteArray()) }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(text)
            json.optString("token").takeIf { it.isNotBlank() && it != "null" }
        }.getOrNull()
    }

    fun connectAndRegister(
        userId: String,
        userName: String,
        serverUrl: String = BuildConfig.SIGNALING_URL
    ) {
        val cleanId = userId.trim()
        val cleanName = userName.trim().ifEmpty { cleanId }
        val cleanUrl = serverUrl.trim().ifEmpty { BuildConfig.SIGNALING_URL }
        if (cleanId.isEmpty()) return

        storage.saveSession(cleanId, cleanName, cleanUrl)
        fetchIceServers(cleanUrl, cleanId)
        fetchFcmTokenIfAvailable()

        _uiState.update {
            it.copy(
                localUserId = cleanId,
                localUserName = cleanName,
                serverUrl = cleanUrl,
                isRegistered = true,
                statusMessage = "جارٍ الاتصال بالسيرفر..."
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val authToken = fetchAuthTokenIfEnabled(cleanUrl, cleanId, cleanName)
            signalingClient?.disconnect()
            signalingClient = SignalingClient(
                serverUrl = cleanUrl,
                listener = object : SignalingClient.Listener {
                    override fun onConnectionChanged(connected: Boolean) {
                        _uiState.update {
                            it.copy(
                                isSocketConnected = connected,
                                statusMessage = if (connected) null else "غير متصل بالسيرفر"
                            )
                        }
                        if (connected) {
                            val pending = pendingAcceptCall
                            if (pending != null) {
                                pendingAcceptCall = null
                                signalingClient?.sendAcceptCall(
                                    pending.callId,
                                    pending.callerId,
                                    _uiState.value.localUserId
                                )
                            }
                        }
                    }

                    override fun onOnlineUsersUpdated(users: List<OnlineUser>) {
                        val myId = _uiState.value.localUserId
                        _uiState.update { it.copy(onlineUsers = users.filter { u -> u.userId != myId }) }
                    }

                    override fun onIncomingCall(info: IncomingCallInfo) {
                        currentCallDirection = CallDirection.INCOMING
                        isCallerSide = false
                        _uiState.update {
                            it.copy(
                                phase = CallPhase.INCOMING_RINGING,
                                callId = info.callId,
                                remoteUserId = info.callerId,
                                remoteUserName = info.callerName,
                                callType = info.callType
                            )
                        }
                        CallNotificationManager.showIncomingCallNotification(
                            context = appContext,
                            callId = info.callId,
                            callerId = info.callerId,
                            callerName = info.callerName,
                            callType = info.callType
                        )
                        startRingingTimeout(isOutgoing = false, info = info)
                    }

                    override fun onCallAccepted(callId: String, calleeId: String) {
                        tonePlayer.stop()
                        ringTimeoutJob?.cancel()
                        _uiState.update { it.copy(phase = CallPhase.CONNECTING) }
                        val state = _uiState.value
                        hasRemoteDescription = false
                        pendingIceCandidates.clear()
                        webRtcClient.startSession(state.callType, isCaller = true)
                        refreshAudioRouteState(state.callType)
                        CallForegroundService.start(appContext, state.remoteUserName, state.callType)
                        webRtcClient.createOffer { offer ->
                            signalingClient?.sendOffer(calleeId, callId, offer)
                        }
                    }

                    override fun onCallRejected(callId: String, reason: String) {
                        recordCallHistory(CallDirection.REJECTED)
                        cleanupCall("تم رفض المكالمة")
                    }

                    override fun onCallBusy(callId: String) {
                        recordCallHistory(CallDirection.MISSED)
                        cleanupCall("المستخدم مشغول في مكالمة أخرى")
                    }

                    override fun onCallUnavailable(callId: String, reason: String) {
                        recordCallHistory(CallDirection.MISSED)
                        cleanupCall("المستخدم غير متاح حاليًا")
                    }

                    override fun onCallEnded(callId: String) {
                        val state = _uiState.value
                        val wasMissedIncoming =
                            state.elapsedSeconds == 0L && currentCallDirection == CallDirection.INCOMING
                        if (wasMissedIncoming && state.remoteUserId != null) {
                            CallNotificationManager.showMissedCallNotification(
                                context = appContext,
                                callerId = state.remoteUserId,
                                callerName = state.remoteUserName.ifBlank { state.remoteUserId },
                                callType = state.callType
                            )
                        }
                        recordCallHistory(
                            if (wasMissedIncoming) CallDirection.MISSED
                            else currentCallDirection ?: CallDirection.OUTGOING
                        )
                        cleanupCall("انتهت المكالمة")
                    }

                    override fun onOfferReceived(fromUserId: String, sdp: SessionDescription) {
                        val callId = _uiState.value.callId ?: return
                        webRtcClient.setRemoteDescription(sdp) {
                            hasRemoteDescription = true
                            flushPendingIceCandidates()
                            webRtcClient.createAnswer { answer ->
                                signalingClient?.sendAnswer(fromUserId, callId, answer)
                            }
                        }
                    }

                    override fun onAnswerReceived(fromUserId: String, sdp: SessionDescription) {
                        webRtcClient.setRemoteDescription(sdp) {
                            hasRemoteDescription = true
                            flushPendingIceCandidates()
                        }
                    }

                    override fun onIceCandidateReceived(fromUserId: String, candidate: IceCandidate) {
                        if (hasRemoteDescription) {
                            webRtcClient.addIceCandidate(candidate)
                        } else {
                            pendingIceCandidates.add(candidate)
                        }
                    }

                    override fun onRemoteMediaStateChanged(isMuted: Boolean, isCameraOn: Boolean) {
                        _uiState.update {
                            it.copy(isRemoteMuted = isMuted, isRemoteCameraOn = isCameraOn)
                        }
                    }

                    override fun onUpgradeToVideoReceived(fromUserId: String, callId: String) {
                        webRtcClient.enableVideoMidCall()
                        _uiState.update {
                            it.copy(
                                callType = CallType.VIDEO,
                                isCameraOn = true,
                                isSpeakerOn = true,
                                audioRoute = if (webRtcClient.isBluetoothAvailable()) {
                                    AudioOutputRoute.BLUETOOTH
                                } else {
                                    AudioOutputRoute.SPEAKER
                                }
                            )
                        }
                        updateProximityState()
                    }
                }
            )
            signalingClient?.connect(cleanId, cleanName, storage.getFcmToken(), authToken)
        }
    }

    fun disconnectSession() {
        cleanupCall(null)
        signalingClient?.disconnect()
        signalingClient = null
        _uiState.update {
            it.copy(
                isRegistered = false,
                isSocketConnected = false,
                onlineUsers = emptyList(),
                searchQuery = "",
                statusMessage = null
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearCallHistory() {
        storage.clearCallHistory()
        _uiState.update { it.copy(callHistory = emptyList()) }
    }

    fun startOutgoingCall(target: OnlineUser, callType: CallType) {
        val state = _uiState.value
        val callId = UUID.randomUUID().toString()
        isDemoCall = false
        isCallerSide = true
        currentCallDirection = CallDirection.OUTGOING

        val btAvailable = webRtcClient.isBluetoothAvailable()
        val initialRoute = when {
            btAvailable -> AudioOutputRoute.BLUETOOTH
            callType == CallType.VIDEO -> AudioOutputRoute.SPEAKER
            else -> AudioOutputRoute.EARPIECE
        }

        _uiState.update {
            it.copy(
                phase = CallPhase.OUTGOING_RINGING,
                callId = callId,
                remoteUserId = target.userId,
                remoteUserName = target.name,
                callType = callType,
                isMuted = false,
                isSpeakerOn = initialRoute == AudioOutputRoute.SPEAKER,
                audioRoute = initialRoute,
                isBluetoothAvailable = btAvailable,
                isCameraOn = callType == CallType.VIDEO,
                isFrontCamera = true,
                isRemoteMuted = false,
                isRemoteCameraOn = true,
                elapsedSeconds = 0L,
                rttMs = null,
                networkQuality = NetworkQuality.EXCELLENT,
                connectionQualityLabel = "جارٍ الرنين...",
                chatMessages = emptyList(),
                unreadChatCount = 0,
                isChatOpen = false,
                statusMessage = null
            )
        }

        tonePlayer.startRingback(viewModelScope)
        startRingingTimeout(isOutgoing = true, info = null)

        signalingClient?.sendCallRequest(
            callId = callId,
            callerId = state.localUserId,
            callerName = state.localUserName,
            calleeId = target.userId,
            callType = callType
        )
    }

    fun acceptIncomingCall(
        callId: String,
        callerId: String,
        callerName: String,
        callType: CallType
    ) {
        ringTimeoutJob?.cancel()
        CallNotificationManager.cancelIncomingNotification(appContext)
        hasRemoteDescription = false
        pendingIceCandidates.clear()
        isDemoCall = false
        isCallerSide = false
        currentCallDirection = CallDirection.INCOMING

        val btAvailable = webRtcClient.isBluetoothAvailable()
        val initialRoute = when {
            btAvailable -> AudioOutputRoute.BLUETOOTH
            callType == CallType.VIDEO -> AudioOutputRoute.SPEAKER
            else -> AudioOutputRoute.EARPIECE
        }

        _uiState.update {
            it.copy(
                phase = CallPhase.CONNECTING,
                callId = callId,
                remoteUserId = callerId,
                remoteUserName = callerName,
                callType = callType,
                isMuted = false,
                isSpeakerOn = initialRoute == AudioOutputRoute.SPEAKER,
                audioRoute = initialRoute,
                isBluetoothAvailable = btAvailable,
                isCameraOn = callType == CallType.VIDEO,
                isFrontCamera = true,
                isRemoteMuted = false,
                isRemoteCameraOn = true,
                elapsedSeconds = 0L,
                chatMessages = emptyList(),
                unreadChatCount = 0,
                isChatOpen = false,
                connectionQualityLabel = "جارٍ تأمين الاتصال..."
            )
        }

        webRtcClient.startSession(callType, isCaller = false)
        CallForegroundService.start(appContext, callerName, callType)

        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendAcceptCall(callId, callerId, _uiState.value.localUserId)
        } else {
            pendingAcceptCall = IncomingCallInfo(callId, callerId, callerName, callType)
            val savedId = storage.getUserId().ifBlank { "user_${System.currentTimeMillis() % 1000}" }
            val savedName = storage.getUserName().ifBlank { savedId }
            val savedUrl = storage.getServerUrl()
            connectAndRegister(savedId, savedName, savedUrl)
        }
    }

    fun rejectIncomingCall(callId: String, callerId: String) {
        ringTimeoutJob?.cancel()
        CallNotificationManager.cancelIncomingNotification(appContext)
        if (_uiState.value.remoteUserId != null) {
            recordCallHistory(CallDirection.REJECTED)
        }
        signalingClient?.sendRejectCall(callId, callerId, _uiState.value.localUserId)
        cleanupCall(null)
    }

    fun endCall() {
        val state = _uiState.value
        if (!isDemoCall && state.callId != null && state.remoteUserId != null) {
            recordCallHistory(currentCallDirection ?: CallDirection.OUTGOING)
            signalingClient?.sendEndCall(state.callId, state.remoteUserId)
        }
        cleanupCall(if (isDemoCall) null else "تم إنهاء المكالمة")
    }

    fun upgradeToVideo() {
        val state = _uiState.value
        if (state.callType == CallType.VIDEO) return

        if (isDemoCall) {
            _uiState.update { it.copy(callType = CallType.VIDEO, isCameraOn = true) }
            return
        }

        val targetId = state.remoteUserId ?: return
        val callId = state.callId ?: return

        webRtcClient.enableVideoMidCall()
        signalingClient?.sendUpgradeToVideo(targetId, callId)
        webRtcClient.createOffer(iceRestart = false) { offer ->
            signalingClient?.sendOffer(targetId, callId, offer, renegotiate = true)
        }

        _uiState.update {
            it.copy(
                callType = CallType.VIDEO,
                isCameraOn = true,
                isSpeakerOn = true,
                audioRoute = if (webRtcClient.isBluetoothAvailable()) {
                    AudioOutputRoute.BLUETOOTH
                } else {
                    AudioOutputRoute.SPEAKER
                }
            )
        }
        updateProximityState()
    }

    private fun triggerIceRestart() {
        val state = _uiState.value
        val targetId = state.remoteUserId ?: return
        val callId = state.callId ?: return
        Log.d(TAG, "Triggering ICE Restart offer for $callId")
        webRtcClient.createOffer(iceRestart = true) { offer ->
            signalingClient?.sendOffer(targetId, callId, offer, renegotiate = true)
        }
    }

    fun sendChatMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!isDemoCall) {
            webRtcClient.sendChatMessage(clean)
        }
        val msg = CallChatMessage(
            id = UUID.randomUUID().toString(),
            senderName = _uiState.value.localUserName.ifBlank { "أنا" },
            text = clean,
            isFromMe = true
        )
        _uiState.update { it.copy(chatMessages = it.chatMessages + msg) }
    }

    fun toggleChatSheet(open: Boolean? = null) {
        _uiState.update {
            val next = open ?: !it.isChatOpen
            it.copy(
                isChatOpen = next,
                unreadChatCount = if (next) 0 else it.unreadChatCount
            )
        }
    }

    fun setInPipMode(inPip: Boolean) {
        _uiState.update { it.copy(isInPipMode = inPip, isChatOpen = if (inPip) false else it.isChatOpen) }
    }

    fun launchVoiceUiDemo() {
        isDemoCall = true
        _uiState.update {
            it.copy(
                phase = CallPhase.CONNECTED,
                callId = "demo-call",
                remoteUserId = "demo",
                remoteUserName = "أحمد محمد",
                callType = CallType.AUDIO,
                isMuted = false,
                isSpeakerOn = false,
                audioRoute = AudioOutputRoute.EARPIECE,
                isBluetoothAvailable = webRtcClient.isBluetoothAvailable(),
                elapsedSeconds = 0L,
                rttMs = 24,
                networkQuality = NetworkQuality.EXCELLENT,
                connectionQualityLabel = "ممتاز • 24ms",
                securityCode = "A7F2-9C4E",
                chatMessages = emptyList(),
                unreadChatCount = 0,
                isChatOpen = false
            )
        }
        startCallTimer()
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        webRtcClient.setMicrophoneMuted(next)
        _uiState.update { it.copy(isMuted = next) }
        notifyRemoteMediaState()
    }

    fun cycleAudioRoute() {
        val btAvailable = webRtcClient.isBluetoothAvailable()
        val current = _uiState.value.audioRoute
        val next = when (current) {
            AudioOutputRoute.EARPIECE -> AudioOutputRoute.SPEAKER
            AudioOutputRoute.SPEAKER -> if (btAvailable) AudioOutputRoute.BLUETOOTH else AudioOutputRoute.EARPIECE
            AudioOutputRoute.BLUETOOTH -> AudioOutputRoute.EARPIECE
        }
        webRtcClient.setAudioRoute(next)
        _uiState.update {
            it.copy(
                audioRoute = next,
                isSpeakerOn = next == AudioOutputRoute.SPEAKER,
                isBluetoothAvailable = btAvailable
            )
        }
        updateProximityState()
    }

    fun toggleSpeaker() {
        cycleAudioRoute()
    }

    fun toggleCamera() {
        val next = !_uiState.value.isCameraOn
        webRtcClient.setCameraEnabled(next)
        _uiState.update { it.copy(isCameraOn = next) }
        notifyRemoteMediaState()
    }

    fun switchCamera() {
        webRtcClient.switchCamera { isFront ->
            _uiState.update { it.copy(isFrontCamera = isFront) }
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient.attachLocalRenderer(renderer)
    }

    fun detachLocalRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient.detachLocalRenderer(renderer)
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient.attachRemoteRenderer(renderer)
    }

    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient.detachRemoteRenderer(renderer)
    }

    private fun refreshAudioRouteState(callType: CallType) {
        val btAvailable = webRtcClient.isBluetoothAvailable()
        val route = when {
            btAvailable -> AudioOutputRoute.BLUETOOTH
            callType == CallType.VIDEO -> AudioOutputRoute.SPEAKER
            else -> AudioOutputRoute.EARPIECE
        }
        _uiState.update {
            it.copy(
                audioRoute = route,
                isSpeakerOn = route == AudioOutputRoute.SPEAKER,
                isBluetoothAvailable = btAvailable
            )
        }
    }

    private fun updateProximityState() {
        val state = _uiState.value
        val shouldEnable = state.phase == CallPhase.CONNECTED &&
            state.callType == CallType.AUDIO &&
            state.audioRoute == AudioOutputRoute.EARPIECE &&
            !isDemoCall
        proximityManager.setEnabled(shouldEnable)
    }

    private fun startRingingTimeout(isOutgoing: Boolean, info: IncomingCallInfo?) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = viewModelScope.launch {
            delay(RING_TIMEOUT_MS)
            val state = _uiState.value
            if (state.phase == CallPhase.OUTGOING_RINGING || state.phase == CallPhase.INCOMING_RINGING) {
                if (isOutgoing && state.callId != null && state.remoteUserId != null) {
                    signalingClient?.sendEndCall(state.callId, state.remoteUserId)
                    recordCallHistory(CallDirection.MISSED)
                    cleanupCall("لا يوجد رد")
                } else if (!isOutgoing && info != null) {
                    CallNotificationManager.showMissedCallNotification(
                        context = appContext,
                        callerId = info.callerId,
                        callerName = info.callerName,
                        callType = info.callType
                    )
                    recordCallHistory(CallDirection.MISSED)
                    cleanupCall("مكالمة فائتة من ${info.callerName}")
                }
            }
        }
    }

    private fun startStatsMonitor() {
        statsJob?.cancel()
        if (isDemoCall) return
        statsJob = viewModelScope.launch {
            while (isActive) {
                delay(3000L)
                webRtcClient.collectCallStats { rttMs, quality ->
                    val label = if (rttMs != null) {
                        "${quality.labelAr} • ${rttMs}ms"
                    } else {
                        "${quality.labelAr} • HD"
                    }
                    _uiState.update {
                        it.copy(
                            rttMs = rttMs,
                            networkQuality = quality,
                            connectionQualityLabel = label
                        )
                    }
                }
            }
        }
    }

    private fun recordCallHistory(direction: CallDirection) {
        if (isDemoCall) return
        val state = _uiState.value
        val remoteId = state.remoteUserId ?: return
        val item = CallHistoryItem(
            id = state.callId ?: UUID.randomUUID().toString(),
            remoteUserId = remoteId,
            remoteUserName = state.remoteUserName.ifBlank { remoteId },
            callType = state.callType,
            direction = direction,
            durationSeconds = state.elapsedSeconds,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = storage.addCallHistory(item)
        _uiState.update { it.copy(callHistory = updated) }
    }

    private fun notifyRemoteMediaState() {
        if (isDemoCall) return
        val state = _uiState.value
        val targetId = state.remoteUserId ?: return
        signalingClient?.sendMediaState(targetId, state.isMuted, state.isCameraOn)
    }

    private fun flushPendingIceCandidates() {
        synchronized(pendingIceCandidates) {
            pendingIceCandidates.forEach { webRtcClient.addIceCandidate(it) }
            pendingIceCandidates.clear()
        }
    }

    private fun startCallTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun cleanupCall(message: String?) {
        timerJob?.cancel()
        timerJob = null
        statsJob?.cancel()
        statsJob = null
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        tonePlayer.stop()
        proximityManager.release()
        networkMonitor.stop()
        hasRemoteDescription = false
        pendingAcceptCall = null
        currentCallDirection = null
        isDemoCall = false
        isCallerSide = false
        pendingIceCandidates.clear()
        CallNotificationManager.cancelIncomingNotification(appContext)
        CallForegroundService.stop(appContext)
        webRtcClient.endSession()
        _uiState.update {
            it.copy(
                phase = CallPhase.IDLE,
                callId = null,
                remoteUserId = null,
                remoteUserName = "",
                isMuted = false,
                isSpeakerOn = false,
                audioRoute = AudioOutputRoute.EARPIECE,
                isCameraOn = true,
                isFrontCamera = true,
                isRemoteMuted = false,
                isRemoteCameraOn = true,
                elapsedSeconds = 0L,
                rttMs = null,
                networkQuality = NetworkQuality.EXCELLENT,
                connectionQualityLabel = "HD",
                securityCode = null,
                chatMessages = emptyList(),
                unreadChatCount = 0,
                isChatOpen = false,
                isInPipMode = false,
                statusMessage = message
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        CallActionBus.setListener(null)
        tonePlayer.stop()
        proximityManager.release()
        networkMonitor.stop()
        signalingClient?.disconnect()
        webRtcClient.release()
    }

    companion object {
        private const val TAG = "CallViewModel"
        private const val RING_TIMEOUT_MS = 35_000L
    }
}

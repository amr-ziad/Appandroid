package com.example.webrtccall.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.ContactsContract
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.data.EncryptedMediaStore
import com.example.webrtccall.media.FileMediaHelper
import com.example.webrtccall.media.ImageMediaHelper
import com.example.webrtccall.media.VoiceNoteManager
import com.example.webrtccall.security.EncryptedBackupManager
import com.example.webrtccall.model.AppTab
import com.example.webrtccall.model.AudioOutputRoute
import com.example.webrtccall.model.CallChatMessage
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallPhase
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.CallUiState
import com.example.webrtccall.model.ChatFolder
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.CustomChatFolder
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.GroupCallPeer
import com.example.webrtccall.model.GroupCallState
import com.example.webrtccall.model.IncomingCallInfo
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.NetworkQuality
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.PendingAttachment
import com.example.webrtccall.model.PrivacyVisibility
import com.example.webrtccall.model.ProfilePhotoItem
import com.example.webrtccall.model.SearchCategory
import com.example.webrtccall.model.StorageUsageStats
import com.example.webrtccall.model.StoryItem
import java.io.File
import java.security.MessageDigest
import com.example.webrtccall.service.AppConnectionManager
import com.example.webrtccall.service.CallActionBus
import com.example.webrtccall.service.CallActionEvent
import com.example.webrtccall.service.CallBackgroundService
import com.example.webrtccall.service.CallForegroundService
import com.example.webrtccall.service.CallNotificationManager
import com.example.webrtccall.service.CallProximityManager
import com.example.webrtccall.service.CallTonePlayer
import com.example.webrtccall.service.NetworkMonitor
import com.example.webrtccall.webrtc.GroupWebRtcManager
import com.example.webrtccall.webrtc.WebRtcClient
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    private val crypto = AppConnectionManager.getCrypto(appContext)
    private val voiceNoteManager = VoiceNoteManager(appContext)
    private val proximityManager = CallProximityManager(appContext)
    private val tonePlayer = CallTonePlayer()

    private val _uiState = MutableStateFlow(
        CallUiState(
            localUserId = storage.getUserId(),
            localUserName = storage.getUserName(),
            localUsername = storage.getUsername(),
            localBio = storage.getBio(),
            profilePhotos = storage.loadProfilePhotos(),
            activeProfilePhotoId = storage.getActiveProfilePhotoId(),
            photoVisibility = storage.getPhotoVisibility(),
            lastSeenVisibility = storage.getLastSeenVisibility(),
            phoneVisibility = storage.getPhoneVisibility(),
            callVisibility = storage.getCallVisibility(),
            notificationsEnabled = storage.isNotificationsEnabled(),
            chatFontScale = storage.getChatFontScale(),
            bubbleCornerDp = storage.getBubbleCornerDp(),
            autoLockMinutes = storage.getAutoLockMinutes(),
            autoCacheCleanDays = storage.getAutoCacheCleanDays(),
            powerSavingMode = storage.isPowerSavingMode(),
            privacyAllowExceptions = storage.getPrivacyAllowExceptions(),
            privacyDenyExceptions = storage.getPrivacyDenyExceptions(),
            savedAccounts = storage.getSavedAccounts(),
            favoriteContacts = storage.getFavoriteContacts(),
            customFolders = storage.getCustomFolders(),
            quickReplies = storage.getQuickReplies(),
            deviceKeyFingerprint = computeShortKeyFingerprint(crypto.getDevicePublicKeyBase64()),
            isRegistered = storage.isLoggedIn(),
            isBackgroundServiceRunning = CallBackgroundService.isRunning,
            isDarkTheme = storage.isDarkTheme(),
            chatWallpaper = storage.getChatWallpaper(),
            isAppLockEnabled = crypto.isPinEnabled(),
            isAppLocked = crypto.isPinEnabled() && storage.isLoggedIn(),
            isScreenshotBlocked = storage.isScreenshotBlocked(),
            blockedPhones = storage.getBlockedPhones(),
            callHistory = storage.loadCallHistory(),
            isFcmReady = storage.getFcmToken() != null,
            linkPreviewsEnabled = storage.isLinkPreviewsEnabled(),
            adaptiveVideoBitrateEnabled = storage.isAdaptiveVideoBitrateEnabled(),
            verifiedPeers = storage.getVerifiedPeers(),
            hasVaultPin = storage.hasVaultPin(),
            backupSchedule = storage.getBackupSchedule(),
            lastBackupTimestamp = storage.getLastBackupTimestamp(),
            use24HourFormat = storage.isUse24HourFormat().also { TimeFormatHelper.use24Hour = it },
            appLanguage = storage.getAppLanguage().also { WaslLocale.currentPreference = it },
            accentPalette = storage.getAccentPalette().also { com.example.webrtccall.ui.theme.WaslAccentPalette.current = it },
            opaqueQrToken = storage.getOrCreateOpaqueQrToken(),
            proxyEnabled = storage.isProxyEnabled(),
            proxyHost = storage.getProxyHost(),
            proxyPort = storage.getProxyPort(),
            proxyType = storage.getProxyType()
        )
    )
    val uiState: StateFlow<CallUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var statsJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private var typingStopJob: Job? = null
    private var lastTypingSentAt: Long = 0L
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
                AppConnectionManager.sendIceCandidate(targetId, callId, candidate)
            }

            override fun onRemoteVideoTrack(videoTrack: VideoTrack) = Unit

            override fun onIceConnectionStateChanged(state: PeerConnection.IceConnectionState) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        tonePlayer.stop()
                        ringTimeoutJob?.cancel()
                        _uiState.update {
                            it.copy(
                                phase = CallPhase.CONNECTED,
                                isIceRestarting = false,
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

    private val callEventDelegate = object : AppConnectionManager.CallEventDelegate {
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
            startRingingTimeout(isOutgoing = false, info = info)
        }

        override fun onCallRinging(callId: String, calleeId: String) {
            val state = _uiState.value
            if (state.phase == CallPhase.OUTGOING_CALLING && (state.callId == null || state.callId == callId)) {
                _uiState.update {
                    it.copy(
                        phase = CallPhase.OUTGOING_RINGING,
                        connectionQualityLabel = "يرن..."
                    )
                }
                tonePlayer.startRingback(viewModelScope)
            }
        }

        override fun onCallAccepted(callId: String, calleeId: String) {
            tonePlayer.stop()
            tonePlayer.playConnectedCue()
            ringTimeoutJob?.cancel()
            _uiState.update { it.copy(phase = CallPhase.CONNECTING) }
            val state = _uiState.value
            hasRemoteDescription = false
            pendingIceCandidates.clear()
            webRtcClient.startSession(state.callType, isCaller = true)
            refreshAudioRouteState(state.callType)
            CallForegroundService.start(appContext, state.remoteUserName, state.callType)
            webRtcClient.createOffer { offer ->
                AppConnectionManager.sendOffer(calleeId, callId, offer)
            }
        }

        override fun onCallRejected(callId: String, reason: String) {
            recordCallHistory(CallDirection.REJECTED)
            tonePlayer.playEndCallCue()
            cleanupCall("تم رفض المكالمة")
        }

        override fun onCallBusy(callId: String) {
            recordCallHistory(CallDirection.MISSED)
            tonePlayer.playBusyTone(viewModelScope)
            cleanupCall("المستخدم مشغول في مكالمة أخرى")
        }

        override fun onCallUnavailable(callId: String, reason: String) {
            recordCallHistory(CallDirection.MISSED)
            tonePlayer.playEndCallCue()
            val friendlyReason = when {
                reason.contains("offline", ignoreCase = true) -> "المستخدم غير متصل بالإنترنت حالياً"
                else -> "المستخدم غير متاح حالياً"
            }
            cleanupCall(friendlyReason)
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
                    AppConnectionManager.sendAnswer(fromUserId, callId, answer)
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

    private var groupCallTimerJob: Job? = null
    private var voiceProgressJob: Job? = null

    private val groupWebRtcManager by lazy {
        GroupWebRtcManager(
            context = appContext,
            eglBase = webRtcClient.eglBase,
            listener = object : GroupWebRtcManager.Listener {
                override fun onOfferCreated(targetUserId: String, sdp: SessionDescription) {
                    val roomId = _uiState.value.groupCall?.roomId ?: return
                    AppConnectionManager.sendGroupCallOffer(roomId, targetUserId, sdp)
                }

                override fun onAnswerCreated(targetUserId: String, sdp: SessionDescription) {
                    val roomId = _uiState.value.groupCall?.roomId ?: return
                    AppConnectionManager.sendGroupCallAnswer(roomId, targetUserId, sdp)
                }

                override fun onIceCandidateGenerated(targetUserId: String, candidate: IceCandidate) {
                    val roomId = _uiState.value.groupCall?.roomId ?: return
                    AppConnectionManager.sendGroupCallIce(roomId, targetUserId, candidate)
                }
            }
        )
    }

    private val groupCallEventDelegate = object : AppConnectionManager.GroupCallEventDelegate {
        override fun onGroupCallPeers(roomId: String, peers: List<GroupCallPeer>) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            _uiState.update { st ->
                st.copy(groupCall = st.groupCall?.copy(peers = peers))
            }
            peers.forEach { p -> groupWebRtcManager.connectToPeer(p.userId, createOffer = true) }
        }

        override fun onGroupCallPeerJoined(roomId: String, peer: GroupCallPeer) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            _uiState.update { st ->
                val cur = st.groupCall ?: return@update st
                val updated = cur.peers.filterNot { it.userId == peer.userId } + peer
                st.copy(groupCall = cur.copy(peers = updated))
            }
        }

        override fun onGroupCallPeerLeft(roomId: String, userId: String) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            groupWebRtcManager.removePeer(userId)
            _uiState.update { st ->
                val cur = st.groupCall ?: return@update st
                st.copy(groupCall = cur.copy(peers = cur.peers.filterNot { it.userId == userId }))
            }
        }

        override fun onGroupCallOffer(roomId: String, fromUserId: String, sdp: SessionDescription) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            groupWebRtcManager.handleRemoteOffer(fromUserId, sdp)
        }

        override fun onGroupCallAnswer(roomId: String, fromUserId: String, sdp: SessionDescription) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            groupWebRtcManager.handleRemoteAnswer(fromUserId, sdp)
        }

        override fun onGroupCallIce(roomId: String, fromUserId: String, candidate: IceCandidate) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            groupWebRtcManager.addIceCandidate(fromUserId, candidate)
        }

        override fun onGroupCallMediaState(roomId: String, userId: String, isMuted: Boolean, isCameraOn: Boolean) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            _uiState.update { st ->
                val cur = st.groupCall ?: return@update st
                val updated = cur.peers.map { p ->
                    if (p.userId == userId) p.copy(isMuted = isMuted, isCameraOn = isCameraOn) else p
                }
                st.copy(groupCall = cur.copy(peers = updated))
            }
        }

        override fun onGroupCallRaiseHand(roomId: String, userId: String, raised: Boolean) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            _uiState.update { st ->
                val cur = st.groupCall ?: return@update st
                val updated = cur.peers.map { p ->
                    if (p.userId == userId) p.copy(isHandRaised = raised) else p
                }
                st.copy(groupCall = cur.copy(peers = updated))
            }
        }

        override fun onGroupCallForceMuted(roomId: String) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            groupWebRtcManager.setMuted(true)
            _uiState.update { st ->
                st.copy(
                    groupCall = st.groupCall?.copy(isMuted = true),
                    statusMessage = "تم كتم الميكروفون بواسطة المشرف"
                )
            }
        }

        override fun onGroupCallKicked(roomId: String) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            groupCallTimerJob?.cancel()
            groupWebRtcManager.endGroupSession()
            _uiState.update {
                it.copy(
                    groupCall = null,
                    statusMessage = "تم إخراجك من المكالمة الجماعية بواسطة المشرف"
                )
            }
        }

        override fun onGroupCallStageMode(roomId: String, enabled: Boolean) {
            if (_uiState.value.groupCall?.roomId != roomId) return
            _uiState.update { st ->
                st.copy(groupCall = st.groupCall?.copy(stageMode = enabled))
            }
        }
    }

    init {
        AppConnectionManager.setCallDelegate(callEventDelegate)
        AppConnectionManager.setGroupCallDelegate(groupCallEventDelegate)
        AppConnectionManager.onUsernameLookupCallback = { found, user, username ->
            if (found && user != null) {
                _uiState.update { it.copy(statusMessage = "تم العثور على @${username} (${user.name}) وإضافته للمتصلين") }
                openChat(user.userId, user.name)
            } else {
                _uiState.update { it.copy(statusMessage = "لم يتم العثور على مستخدم بالاسم @$username") }
            }
        }
        AppConnectionManager.onQrTokenResolvedCallback = { found, userId, name, _ ->
            if (found && !userId.isNullOrBlank()) {
                val resolvedName = name?.takeIf { it.isNotBlank() } ?: "مستخدم وَصل"
                _uiState.update { it.copy(statusMessage = "تم التحقق من رابط QR وفتح المحادثة مع $resolvedName") }
                openChat(userId, resolvedName)
            } else {
                _uiState.update { it.copy(statusMessage = "رمز QR غير صالح أو منتهي الصلاحية") }
            }
        }
        com.example.webrtccall.security.TlsPinningHelper.configureProxy(
            storage.isProxyEnabled(),
            storage.getProxyHost(),
            storage.getProxyPort(),
            storage.getProxyType()
        )
        fetchFcmTokenIfAvailable()
        observeConnectionManager()

        CallActionBus.setListener { event ->
            when (event) {
                is CallActionEvent.Reject -> rejectIncomingCall(event.callId, event.callerId)
                CallActionEvent.EndCall -> endCall()
                is CallActionEvent.FcmTokenRefreshed -> {
                    _uiState.update { it.copy(isFcmReady = true) }
                    val userId = _uiState.value.localUserId
                    if (userId.isNotBlank()) {
                        AppConnectionManager.sendFcmTokenUpdate(userId, event.token)
                    }
                }
            }
        }

        if (storage.isLoggedIn()) {
            startAlwaysOnSession()
        }
    }

    private fun observeConnectionManager() {
        viewModelScope.launch {
            AppConnectionManager.activeSessions.collect { sessions ->
                _uiState.update { it.copy(activeSessions = sessions) }
            }
        }
        viewModelScope.launch {
            var lastSwitchTs = 0L
            AppConnectionManager.networkSwitchEvent.collect { ts ->
                if (ts > 0L && ts != lastSwitchTs) {
                    lastSwitchTs = ts
                    val st = _uiState.value
                    if (!isDemoCall && (st.phase == CallPhase.CONNECTED || st.phase == CallPhase.CONNECTING)) {
                        triggerIceRestart()
                    }
                }
            }
        }
        viewModelScope.launch {
            AppConnectionManager.rooms.collect { roomList ->
                _uiState.update { it.copy(rooms = roomList) }
            }
        }
        viewModelScope.launch {
            AppConnectionManager.stories.collect { storyList ->
                _uiState.update { it.copy(stories = storyList) }
            }
        }
        viewModelScope.launch {
            AppConnectionManager.pendingDeviceLoginRequest.collect { req ->
                _uiState.update { it.copy(pendingDeviceLoginRequest = req) }
            }
        }
        viewModelScope.launch {
            AppConnectionManager.authSecurityNotice.collect { notice ->
                if (!notice.isNullOrBlank()) {
                    _uiState.update { it.copy(statusMessage = notice) }
                    AppConnectionManager.clearAuthSecurityNotice()
                }
            }
        }
        viewModelScope.launch {
            AppConnectionManager.identityKeyChangedPeers.collect { peers ->
                _uiState.update { it.copy(identityKeyChangedPeers = peers) }
            }
        }
        _uiState.update {
            it.copy(
                rooms = storage.loadRooms(),
                recoveryKey = crypto.getOrCreateRecoveryKey(),
                lastSeenCallsTabMillis = storage.getLastSeenCallsTabMillis(),
                isDuressPinEnabled = crypto.isDuressPinEnabled(),
                wipeOnFailedPin = storage.isWipeOnFailedPin(),
                hideNotificationPreview = storage.isHideNotificationPreview(),
                deviceIntegritySummary = com.example.webrtccall.security.SecurityIntegrityHelper.evaluate(appContext).summaryAr
            )
        }
        // Auto-remove old cached files exceeding autoCacheCleanDays
        viewModelScope.launch(Dispatchers.IO) {
            val maxAgeMs = storage.getAutoCacheCleanDays() * 86_400_000L
            val cutoff = System.currentTimeMillis() - maxAgeMs
            runCatching {
                appContext.cacheDir.listFiles()?.forEach { f ->
                    if (f.isFile && f.lastModified() < cutoff) f.delete()
                }
            }
        }
        viewModelScope.launch {
            combine(
                AppConnectionManager.internetStatus,
                AppConnectionManager.serverPingMs
            ) { netStatus, pingMs -> netStatus to pingMs }.collect { (netStatus, pingMs) ->
                _uiState.update { it.copy(internetStatus = netStatus, serverPingMs = pingMs) }
            }
        }
        viewModelScope.launch {
            combine(
                AppConnectionManager.isConnected,
                AppConnectionManager.onlineUsers,
                AppConnectionManager.typingPeers,
                AppConnectionManager.messagesVersion
            ) { connected, users, typing, _ ->
                QuadState(connected, users, typing)
            }.collectLatest { (connected, users, typing) ->
                if (connected) {
                    val pending = pendingAcceptCall
                    if (pending != null) {
                        pendingAcceptCall = null
                        AppConnectionManager.sendAcceptCall(
                            pending.callId,
                            pending.callerId,
                            _uiState.value.localUserId
                        )
                    }
                }
                val openPeer = _uiState.value.openChatPeerPhone
                val snapshot = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    val onlinePhones = users.filter { it.isOnline }.map { CallStorage.normalizePhone(it.userId) }.toSet()
                    val onlineNames = users.associate { CallStorage.normalizePhone(it.userId) to it.name }
                    val avatarMap = users.associate { CallStorage.normalizePhone(it.userId) to it.avatarBase64 }
                    val lastSeenMap = users.associate { CallStorage.normalizePhone(it.userId) to it.lastSeenMillis }
                    val threads = storage.buildChatThreads(onlinePhones, onlineNames, avatarMap, typing, lastSeenMap)
                    val activeMessages = if (openPeer != null) {
                        storage.loadMessagesPage(openPeer, limit = 80)
                    } else {
                        emptyList()
                    }
                    val myPhone = storage.getUserId()
                    val unjoined = storage.getSavedContactsMap()
                        .entries
                        .filter { (p, _) ->
                            !CallStorage.phonesMatch(p, myPhone) &&
                                users.none { u -> CallStorage.phonesMatch(u.userId, p) }
                        }
                        .map { (p, n) -> OnlineUser(userId = p, name = n.ifBlank { p }, isOnline = false) }
                        .sortedBy { it.name }
                    val starred = storage.loadStarredMessages()
                    Triple(threads, activeMessages, Pair(unjoined, starred))
                }
                val (threads, activeMessages, unjoinedAndStarred) = snapshot
                val (unjoined, starred) = unjoinedAndStarred

                _uiState.update {
                    val mergedActive = if (it.openChatPeerPhone == openPeer && openPeer != null) {
                        // Preserve any optimistic outgoing messages not yet flushed to SQLite
                        val dbIds = activeMessages.mapTo(HashSet()) { m -> m.id }
                        val pendingOptimistic = it.activeThreadMessages.filter { m -> m.isFromMe && m.id !in dbIds && (System.currentTimeMillis() - m.timestampMillis) < 10_000L }
                        (activeMessages + pendingOptimistic).sortedBy { m -> m.timestampMillis }
                    } else {
                        it.activeThreadMessages
                    }
                    it.copy(
                        isSocketConnected = connected,
                        isBackgroundServiceRunning = CallBackgroundService.isRunning,
                        onlineUsers = users,
                        savedUnjoinedContacts = unjoined,
                        isSyncingContacts = false,
                        typingPeers = typing,
                        chatThreads = threads,
                        activeThreadMessages = mergedActive,
                        starredMessages = starred,
                        statusMessage = if (connected && it.statusMessage == "غير متصل بالسيرفر") null else it.statusMessage
                    )
                }
            }
        }
    }

    private data class QuadState(
        val connected: Boolean,
        val users: List<OnlineUser>,
        val typing: Set<String>
    )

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
                                AppConnectionManager.sendFcmTokenUpdate(userId, token)
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Failed to fetch FCM token", e)
                    }
            }
        }
    }

    private fun fetchIceServers(userId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val base = storage.getServerUrl().trimEnd('/')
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

    fun loginWithPhone(rawPhone: String, userName: String, recoveryKey: String? = null) {
        val cleanPhone = CallStorage.normalizePhone(rawPhone)
        val cleanName = userName.trim().ifEmpty { cleanPhone }
        if (cleanPhone.length < 7) {
            _uiState.update { it.copy(statusMessage = "يرجى إدخال رقم جوال صحيح") }
            return
        }
        AppConnectionManager.setPendingRecoveryKey(recoveryKey)
        storage.saveSession(cleanPhone, cleanName)
        _uiState.update {
            it.copy(
                localUserId = cleanPhone,
                localUserName = cleanName,
                isRegistered = true,
                statusMessage = null
            )
        }
        startAlwaysOnSession(forceReconnect = true)
    }

    private fun startAlwaysOnSession(forceReconnect: Boolean = false) {
        val phone = storage.getUserId()
        if (phone.isBlank()) return
        fetchIceServers(phone)
        fetchFcmTokenIfAvailable()
        CallBackgroundService.start(appContext)
        AppConnectionManager.ensureConnected(appContext, forceReconnect = forceReconnect)
        _uiState.update { it.copy(isBackgroundServiceRunning = true) }
    }

    fun disconnectSession() {
        cleanupCall(null)
        closeChat()
        storage.clearSession()
        CallBackgroundService.stop(appContext)
        AppConnectionManager.disconnectAll()
        _uiState.update {
            it.copy(
                isRegistered = false,
                isSocketConnected = false,
                isBackgroundServiceRunning = false,
                onlineUsers = emptyList(),
                searchQuery = "",
                statusMessage = null
            )
        }
    }

    // --- Telegram-Style Navigation & Direct Messaging ---

    fun selectTab(tab: AppTab) {
        if (tab == AppTab.CALLS) {
            val now = System.currentTimeMillis()
            storage.setLastSeenCallsTabMillis(now)
            _uiState.update { it.copy(activeTab = tab, lastSeenCallsTabMillis = now) }
        } else {
            _uiState.update { it.copy(activeTab = tab) }
        }
    }

    fun selectFolder(folder: ChatFolder) {
        _uiState.update { it.copy(activeFolder = folder) }
    }

    fun toggleArchiveChat(phone: String) {
        storage.toggleArchivePhone(phone)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun toggleMuteChat(phone: String) {
        storage.toggleMutePhone(phone)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun createRoom(name: String, isChannel: Boolean) {
        // Do NOT auto-add all contacts: create the group with ONLY the creator,
        // then let the creator pick friends from Wasl, enter a phone, or share invite code.
        AppConnectionManager.sendCreateRoom(name, isChannel, emptyList())
        _uiState.update {
            it.copy(
                statusMessage = if (isChannel) {
                    "تم إنشاء القناة «$name» — افتحها لإضافة المشتركين أو مشاركة كود الدعوة"
                } else {
                    "تم إنشاء المجموعة «$name» — افتحها الآن لإضافة من تختارهم من أصدقائك"
                }
            )
        }
    }

    fun openRoom(roomId: String) {
        _uiState.update { it.copy(openRoomId = roomId) }
    }

    fun closeRoom() {
        _uiState.update { it.copy(openRoomId = null) }
    }

    fun sendRoomMessage(text: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendRoomMessage(roomId, UUID.randomUUID().toString(), text = text)
    }

    fun createRoomPoll(question: String, options: List<String>) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendRoomMessage(
            roomId = roomId,
            id = UUID.randomUUID().toString(),
            pollQuestion = question,
            pollOptions = options
        )
    }

    fun voteRoomPoll(messageId: String, optionIndex: Int) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendVotePoll(roomId, messageId, optionIndex)
    }

    fun addRoomMember(memberPhone: String) {
        val roomId = _uiState.value.openRoomId ?: return
        val clean = CallStorage.normalizePhone(memberPhone)
        if (clean.length < 7) return
        AppConnectionManager.sendAddRoomMember(roomId, clean)
        _uiState.update { it.copy(statusMessage = "تمت إضافة $clean إلى المجموعة") }
    }

    fun addRoomMembers(memberPhones: List<String>) {
        val roomId = _uiState.value.openRoomId ?: return
        val cleaned = memberPhones.map { CallStorage.normalizePhone(it) }.filter { it.length >= 7 }.distinct()
        if (cleaned.isEmpty()) return
        cleaned.forEach { AppConnectionManager.sendAddRoomMember(roomId, it) }
        _uiState.update { it.copy(statusMessage = "تمت إضافة ${cleaned.size} عضو إلى المجموعة بنجاح") }
    }

    fun removeRoomMember(memberPhone: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendRemoveRoomMember(roomId, memberPhone)
    }

    fun toggleRoomAdmin(memberPhone: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendToggleRoomAdmin(roomId, memberPhone)
    }

    fun updateRoomInfo(name: String, description: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendUpdateRoomInfo(roomId, name, description)
    }

    fun sendRoomImage(uri: Uri) {
        val roomId = _uiState.value.openRoomId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val base64 = ImageMediaHelper.compressUriToBase64(appContext, uri, maxDim = 640) ?: return@launch
            AppConnectionManager.sendRoomMessage(
                roomId = roomId,
                id = UUID.randomUUID().toString(),
                text = "🖼️ صورة",
                kind = MessageKind.IMAGE.raw,
                mediaData = base64
            )
        }
    }

    fun sendRoomFile(uri: Uri) {
        val roomId = _uiState.value.openRoomId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val pair = FileMediaHelper.readUriAsWirePayload(appContext, uri) ?: return@launch
            val (wireJson, meta) = pair
            AppConnectionManager.sendRoomMessage(
                roomId = roomId,
                id = UUID.randomUUID().toString(),
                text = "📎 ${meta.name}",
                kind = MessageKind.FILE.raw,
                mediaData = wireJson,
                fileName = meta.name
            )
        }
    }

    fun toggleRoomVoiceRecording() {
        val roomId = _uiState.value.openRoomId ?: return
        if (!_uiState.value.isRecordingVoice) {
            val started = voiceNoteManager.startRecording()
            _uiState.update { it.copy(isRecordingVoice = started, voiceRecordingSeconds = 0) }
            if (started) {
                voiceRecordingTimerJob?.cancel()
                voiceRecordingTimerJob = viewModelScope.launch {
                    var secs = 0
                    while (_uiState.value.isRecordingVoice) {
                        delay(1000L)
                        secs++
                        _uiState.update { it.copy(voiceRecordingSeconds = secs) }
                    }
                }
            }
        } else {
            voiceRecordingTimerJob?.cancel()
            _uiState.update { it.copy(isRecordingVoice = false, voiceRecordingSeconds = 0) }
            val result = voiceNoteManager.stopAndEncode() ?: return
            val (base64Audio, durationSec) = result
            AppConnectionManager.sendRoomMessage(
                roomId = roomId,
                id = UUID.randomUUID().toString(),
                text = "🎤 رسالة صوتية (${durationSec} ث)",
                kind = MessageKind.VOICE.raw,
                mediaData = base64Audio
            )
        }
    }

    fun startGroupCall(roomId: String, roomName: String, callType: CallType) {
        val myPhone = _uiState.value.localUserId
        val room = _uiState.value.rooms.firstOrNull { it.id == roomId }
        val isAdmin = room == null || room.ownerPhone == myPhone || myPhone in room.admins
        groupWebRtcManager.startGroupSession(callType)
        _uiState.update {
            it.copy(
                groupCall = GroupCallState(
                    roomId = roomId,
                    roomName = roomName,
                    callType = callType,
                    isMuted = false,
                    isCameraOn = callType == CallType.VIDEO,
                    isSpeakerOn = true,
                    isAdmin = isAdmin,
                    stageMode = false,
                    elapsedSeconds = 0L
                )
            )
        }
        AppConnectionManager.joinGroupCall(roomId, callType)
        groupCallTimerJob?.cancel()
        groupCallTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.groupCall != null) {
                delay(1000L)
                _uiState.update { st ->
                    st.copy(groupCall = st.groupCall?.copy(elapsedSeconds = (st.groupCall.elapsedSeconds + 1L)))
                }
            }
        }
    }

    fun toggleGroupCallMute() {
        val cur = _uiState.value.groupCall ?: return
        val next = !cur.isMuted
        groupWebRtcManager.setMuted(next)
        AppConnectionManager.sendGroupCallMediaState(cur.roomId, next, cur.isCameraOn)
        _uiState.update { it.copy(groupCall = cur.copy(isMuted = next)) }
    }

    fun toggleGroupCallCamera() {
        val cur = _uiState.value.groupCall ?: return
        val next = !cur.isCameraOn
        AppConnectionManager.sendGroupCallMediaState(cur.roomId, cur.isMuted, next)
        _uiState.update { it.copy(groupCall = cur.copy(isCameraOn = next)) }
    }

    fun toggleGroupCallSpeaker() {
        val cur = _uiState.value.groupCall ?: return
        val next = !cur.isSpeakerOn
        groupWebRtcManager.setSpeakerOn(next)
        _uiState.update { it.copy(groupCall = cur.copy(isSpeakerOn = next)) }
    }

    fun toggleGroupCallRaiseHand() {
        val cur = _uiState.value.groupCall ?: return
        val next = !cur.isHandRaised
        AppConnectionManager.sendGroupCallRaiseHand(cur.roomId, next)
        _uiState.update { it.copy(groupCall = cur.copy(isHandRaised = next)) }
    }

    fun toggleGroupCallStageMode() {
        val cur = _uiState.value.groupCall ?: return
        val next = !cur.stageMode
        AppConnectionManager.sendGroupCallStageMode(cur.roomId, next)
        _uiState.update { it.copy(groupCall = cur.copy(stageMode = next)) }
    }

    fun adminMuteGroupPeer(targetUserId: String) {
        val cur = _uiState.value.groupCall ?: return
        AppConnectionManager.sendGroupCallAdminMute(cur.roomId, targetUserId)
    }

    fun adminKickGroupPeer(targetUserId: String) {
        val cur = _uiState.value.groupCall ?: return
        AppConnectionManager.sendGroupCallAdminKick(cur.roomId, targetUserId)
    }

    fun updateRoomPermissions(allowMedia: Boolean, allowPolls: Boolean, signMessages: Boolean, requireApproval: Boolean) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendUpdateRoomPermissions(roomId, allowMedia, allowPolls, signMessages, requireApproval)
    }

    fun toggleMuteRoomMember(phone: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendToggleMuteMember(roomId, phone)
    }

    fun revokeRoomInviteCode() {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendRevokeRoomInvite(roomId)
    }

    fun handleRoomJoinRequest(phone: String, approve: Boolean) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendHandleJoinRequest(roomId, phone, approve)
    }

    fun pinRoomMessage(messageId: String?) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendPinRoomMessage(roomId, messageId)
    }

    fun deleteRoomMessage(messageId: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendDeleteRoomMessage(roomId, messageId)
    }

    fun reactRoomMessage(messageId: String, emoji: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendReactRoomMessage(roomId, messageId, emoji)
    }

    fun addRoomComment(messageId: String, text: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendAddRoomComment(roomId, messageId, text)
    }

    fun leaveOrDeleteOpenRoom() {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendLeaveRoom(roomId)
        closeRoom()
    }

    fun clearActiveChatHistory() {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        viewModelScope.launch(Dispatchers.IO) {
            storage.loadMessagesForPeer(peerPhone).forEach { msg ->
                EncryptedMediaStore.deleteIfFileRef(appContext, msg.text)
            }
            storage.clearMessagesForPeer(peerPhone)
            AppConnectionManager.notifyMessagesChanged()
            _uiState.update { it.copy(statusMessage = "تم مسح سجل المحادثة وملفاتها") }
        }
    }

    fun togglePinChat(phone: String) {
        storage.togglePinChat(phone)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun lookupByUsername(username: String) {
        val clean = username.trim().removePrefix("@")
        if (clean.length < 2) return
        AppConnectionManager.sendLookupUsername(clean)
        _uiState.update { it.copy(statusMessage = "جارٍ البحث عن @$clean في وَصل...") }
    }

    fun toggleFavoriteContact(phone: String) {
        val updated = storage.toggleFavoriteContact(phone)
        _uiState.update { it.copy(favoriteContacts = updated) }
        AppConnectionManager.sendSyncFavorites(updated.toList())
    }

    fun respondDeviceLoginApproval(requestId: String, approved: Boolean) {
        AppConnectionManager.sendRespondDeviceApproval(requestId, approved)
        _uiState.update {
            it.copy(
                pendingDeviceLoginRequest = null,
                statusMessage = if (approved) "تمت الموافقة على تسجيل دخول جهازك الجديد" else "تم رفض محاولة الدخول وحظرها 🛡️"
            )
        }
    }

    fun regenerateRecoveryKey() {
        val newKey = crypto.regenerateRecoveryKey()
        AppConnectionManager.sendUpdateRecoveryHash(crypto.getRecoveryKeyHash())
        _uiState.update {
            it.copy(
                recoveryKey = newKey,
                statusMessage = "تم توليد رمز استرداد جديد ومزامنته بأمان (Zero-Knowledge)"
            )
        }
    }

    fun dismissIdentityKeyAlert(peerPhone: String) {
        AppConnectionManager.dismissIdentityKeyChanged(peerPhone)
    }

    fun deleteStory(storyId: String) {
        AppConnectionManager.sendDeleteStory(storyId)
        _uiState.update {
            it.copy(
                stories = it.stories.filterNot { s -> s.id == storyId },
                statusMessage = "تم حذف قصتك بنجاح"
            )
        }
    }

    fun minimizeActiveCall() {
        val ph = _uiState.value.phase
        if (ph == CallPhase.CONNECTED || ph == CallPhase.CONNECTING || ph == CallPhase.OUTGOING_CALLING || ph == CallPhase.OUTGOING_RINGING) {
            _uiState.update { it.copy(isCallMinimized = true) }
        }
    }

    fun restoreActiveCall() {
        _uiState.update { it.copy(isCallMinimized = false) }
    }

    fun renameSavedContact(phone: String, newName: String) {
        storage.renameSavedContact(phone, newName)
        AppConnectionManager.notifyMessagesChanged()
        _uiState.update { st ->
            st.copy(
                onlineUsers = st.onlineUsers.map { u ->
                    if (CallStorage.phonesMatch(u.userId, phone)) u.copy(name = newName) else u
                },
                statusMessage = "تم تحديث الاسم إلى $newName"
            )
        }
    }

    fun deleteSavedContact(phone: String) {
        storage.deleteSavedContact(phone)
        AppConnectionManager.notifyMessagesChanged()
        _uiState.update { st ->
            st.copy(
                onlineUsers = st.onlineUsers.filterNot { CallStorage.phonesMatch(it.userId, phone) },
                statusMessage = "تم حذف جهة الاتصال من المحفوظات"
            )
        }
    }

    fun toggleHiddenVaultChat(phone: String) {
        storage.toggleHiddenVaultChat(phone)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun setVaultUnlocked(unlocked: Boolean) {
        _uiState.update { it.copy(isVaultUnlocked = unlocked) }
    }

    fun selectCustomFolder(folderId: String?) {
        _uiState.update { it.copy(activeCustomFolderId = folderId) }
    }

    fun createCustomFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val next = _uiState.value.customFolders + CustomChatFolder(id = "cf_${System.currentTimeMillis()}", name = clean)
        storage.saveCustomFolders(next)
        _uiState.update { it.copy(customFolders = next) }
    }

    fun toggleChatInCustomFolder(folderId: String, peerPhone: String) {
        val norm = CallStorage.normalizePhone(peerPhone)
        val updated = _uiState.value.customFolders.map { f ->
            if (f.id == folderId) {
                val nextSet = if (norm in f.peerPhones) f.peerPhones - norm else f.peerPhones + norm
                f.copy(peerPhones = nextSet)
            } else f
        }
        storage.saveCustomFolders(updated)
        _uiState.update { it.copy(customFolders = updated) }
    }

    fun addQuickReply(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + _uiState.value.quickReplies.filterNot { it == clean }).take(15)
        storage.saveQuickReplies(updated)
        _uiState.update { it.copy(quickReplies = updated) }
    }

    fun confirmSendPendingWithCaption(caption: String) {
        confirmSendPendingAttachment()
        if (caption.isNotBlank()) {
            sendDirectMessage(caption, null, null)
        }
    }

    fun declineIncomingCallWithMessage(callId: String, callerId: String, callerName: String, message: String) {
        rejectIncomingCall(callId, callerId)
        val norm = CallStorage.normalizePhone(callerId)
        if (norm.isBlank() || message.isBlank()) return
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        storage.addDirectMessage(
            DirectMessage(
                id = msgId,
                peerPhone = norm,
                peerName = callerName.ifBlank { norm },
                text = message,
                isFromMe = true,
                kind = MessageKind.TEXT,
                timestampMillis = now
            )
        )
        AppConnectionManager.sendEncryptedDirectMessage(
            context = appContext,
            id = msgId,
            toUserId = norm,
            plainText = message,
            timestamp = now,
            kind = MessageKind.TEXT
        )
        AppConnectionManager.notifyMessagesChanged()
    }

    fun getChatDraft(peerPhone: String): String = storage.getChatDraft(peerPhone)

    fun updateChatDraft(peerPhone: String, text: String) {
        storage.setChatDraft(peerPhone, text)
    }

    fun selectSearchCategory(cat: SearchCategory) {
        _uiState.update { it.copy(searchCategory = cat) }
    }

    fun publishTextStory(
        caption: String,
        bgColorIndex: Int = 0,
        privacy: String = "contacts",
        durationHours: Int = 24
    ) {
        if (caption.isBlank()) return
        AppConnectionManager.sendPublishStory(
            id = UUID.randomUUID().toString(),
            caption = caption.trim(),
            imageBase64 = null,
            bgColorIndex = bgColorIndex,
            privacy = privacy,
            durationHours = durationHours
        )
        _uiState.update { it.copy(statusMessage = "تم نشر قصتك (${durationHours} ساعة) بنجاح") }
    }

    fun publishImageStory(
        uri: Uri,
        caption: String = "",
        privacy: String = "contacts",
        durationHours: Int = 24
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val b64 = ImageMediaHelper.compressUriToBase64(appContext, uri, maxDim = 640) ?: return@launch
            AppConnectionManager.sendPublishStory(
                id = UUID.randomUUID().toString(),
                caption = caption.trim(),
                imageBase64 = b64,
                bgColorIndex = 0,
                privacy = privacy,
                durationHours = durationHours
            )
            _uiState.update { it.copy(statusMessage = "تم نشر قصة الصورة (${durationHours} ساعة) بنجاح") }
        }
    }

    fun markStoryViewed(story: StoryItem) {
        if (story.userId != _uiState.value.localUserId) {
            AppConnectionManager.sendViewStory(story.id, story.userId)
        }
    }

    fun replyToStory(story: StoryItem, replyText: String) {
        val clean = replyText.trim()
        if (clean.isEmpty() || story.userId == _uiState.value.localUserId) return
        val storyPreview = story.caption.take(36).ifBlank { "صورة القصة" }
        val composed = "↩️ رد على قصتك ($storyPreview): $clean"
        val prevOpen = _uiState.value.openChatPeerPhone
        val prevName = _uiState.value.openChatPeerName
        openChat(story.userId, story.userName)
        sendDirectMessage(composed)
        if (prevOpen == null) {
            closeChat()
        } else if (prevOpen != story.userId) {
            openChat(prevOpen, prevName)
        }
        _uiState.update { it.copy(statusMessage = "تم إرسال ردّك إلى ${story.userName}") }
    }

    fun switchOrAddAccount(phone: String, name: String) {
        val cleanPhone = CallStorage.normalizePhone(phone)
        if (cleanPhone.length < 7) return
        val cleanName = name.trim().ifBlank { cleanPhone }
        storage.saveSession(cleanPhone, cleanName)
        _uiState.update {
            it.copy(
                localUserId = cleanPhone,
                localUserName = cleanName,
                savedAccounts = storage.getSavedAccounts(),
                statusMessage = "تم التبديل إلى حساب $cleanName ($cleanPhone)"
            )
        }
        startAlwaysOnSession(forceReconnect = true)
    }

    fun sendSilentMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        sendDirectMessage("[SILENT]$clean", null, null)
    }

    fun sendLocationMessage(label: String) {
        val clean = label.trim()
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        if (clean.isEmpty()) return
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val isSelf = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
        storage.addDirectMessage(
            DirectMessage(
                id = msgId, peerPhone = peerPhone, peerName = peerName, text = clean,
                isFromMe = true, kind = MessageKind.LOCATION, timestampMillis = now,
                isDelivered = isSelf, isRead = isSelf
            )
        )
        if (!isSelf) {
            AppConnectionManager.sendEncryptedDirectMessage(
                context = appContext, id = msgId, toUserId = peerPhone, plainText = clean,
                timestamp = now, kind = MessageKind.LOCATION
            )
        }
        AppConnectionManager.notifyMessagesChanged()
    }

    fun sendContactCard(name: String, phone: String) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val payload = "${name.trim()}|${phone.trim()}"
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val isSelf = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
        storage.addDirectMessage(
            DirectMessage(
                id = msgId, peerPhone = peerPhone, peerName = peerName, text = payload,
                isFromMe = true, kind = MessageKind.CONTACT, timestampMillis = now,
                isDelivered = isSelf, isRead = isSelf
            )
        )
        if (!isSelf) {
            AppConnectionManager.sendEncryptedDirectMessage(
                context = appContext, id = msgId, toUserId = peerPhone, plainText = payload,
                timestamp = now, kind = MessageKind.CONTACT
            )
        }
        AppConnectionManager.notifyMessagesChanged()
    }

    fun sendRoomTopicMessage(text: String, topicName: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendRoomMessage(roomId, UUID.randomUUID().toString(), text = text, topicName = topicName)
    }

    fun createRoomQuizPoll(question: String, options: List<String>, correctIndex: Int) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendRoomMessage(
            roomId = roomId, id = UUID.randomUUID().toString(),
            pollQuestion = question, pollOptions = options, quizCorrectIndex = correctIndex
        )
    }

    fun updateRoomSettings(slowModeSec: Int, protectContent: Boolean) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendUpdateRoomSettings(roomId, slowModeSec, protectContent)
    }

    fun addRoomTopic(topicName: String) {
        val roomId = _uiState.value.openRoomId ?: return
        AppConnectionManager.sendAddRoomTopic(roomId, topicName)
    }

    fun joinRoomByCode(code: String) {
        AppConnectionManager.sendJoinRoomByCode(code)
        _uiState.update { it.copy(statusMessage = "جارٍ الانضمام برمز الدعوة $code...") }
    }

    fun setBubbleCornerDp(dp: Int) {
        storage.setBubbleCornerDp(dp)
        _uiState.update { it.copy(bubbleCornerDp = dp) }
    }

    fun setAutoLockMinutes(mins: Int) {
        storage.setAutoLockMinutes(mins)
        _uiState.update { it.copy(autoLockMinutes = mins) }
    }

    fun setAutoCacheDays(days: Int) {
        storage.setAutoCacheCleanDays(days)
        _uiState.update { it.copy(autoCacheCleanDays = days) }
    }

    fun togglePowerSaving() {
        val next = !_uiState.value.powerSavingMode
        storage.setPowerSavingMode(next)
        _uiState.update { it.copy(powerSavingMode = next) }
    }

    fun addPrivacyException(phone: String, allow: Boolean) {
        val updated = storage.addPrivacyException(phone, allow)
        _uiState.update {
            if (allow) it.copy(privacyAllowExceptions = updated)
            else it.copy(privacyDenyExceptions = updated)
        }
    }

    fun removePrivacyException(phone: String, allow: Boolean) {
        val updated = storage.removePrivacyException(phone, allow)
        _uiState.update {
            if (allow) it.copy(privacyAllowExceptions = updated)
            else it.copy(privacyDenyExceptions = updated)
        }
    }

    fun leaveGroupCall() {
        val cur = _uiState.value.groupCall ?: return
        groupCallTimerJob?.cancel()
        AppConnectionManager.leaveGroupCall(cur.roomId)
        groupWebRtcManager.endGroupSession()
        _uiState.update { it.copy(groupCall = null) }
    }

    fun scheduleDirectMessage(text: String, delayMinutes: Int) {
        val clean = text.trim()
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        if (clean.isEmpty()) return
        viewModelScope.launch {
            delay(delayMinutes * 60_000L)
            val msgId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val isSelf = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
            storage.addDirectMessage(
                DirectMessage(
                    id = msgId,
                    peerPhone = peerPhone,
                    peerName = peerName,
                    text = clean,
                    isFromMe = true,
                    kind = MessageKind.TEXT,
                    timestampMillis = now,
                    isDelivered = isSelf,
                    isRead = isSelf
                )
            )
            if (!isSelf) {
                AppConnectionManager.sendEncryptedDirectMessage(
                    context = appContext,
                    id = msgId,
                    toUserId = peerPhone,
                    plainText = clean,
                    timestamp = now,
                    kind = MessageKind.TEXT
                )
            }
            AppConnectionManager.notifyMessagesChanged()
        }
    }

    fun toggleStarMessage(messageId: String) {
        storage.toggleStarDirectMessage(messageId)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun cycleVoicePlaybackSpeed() {
        val next = when (_uiState.value.voicePlaybackSpeed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        voiceNoteManager.setPlaybackSpeed(next)
        _uiState.update { it.copy(voicePlaybackSpeed = next) }
    }

    fun startScreenShare(mediaProjectionData: Intent) {
        val state = _uiState.value
        CallForegroundService.start(appContext, state.remoteUserName, CallType.VIDEO, screenShare = true)
        webRtcClient.startScreenShare(mediaProjectionData) {
            _uiState.update { it.copy(isScreenSharing = false) }
        }
        _uiState.update { it.copy(isScreenSharing = true) }
    }

    fun stopScreenShare() {
        webRtcClient.stopScreenShare()
        _uiState.update { it.copy(isScreenSharing = false) }
    }

    fun openChat(peerPhone: String, peerName: String) {
        val rawNorm = CallStorage.normalizePhone(peerPhone)
        if (rawNorm.isBlank()) return
        val matchedOnline = _uiState.value.onlineUsers.firstOrNull { CallStorage.phonesMatch(it.userId, rawNorm) }
        val norm = matchedOnline?.let { CallStorage.normalizePhone(it.userId) } ?: rawNorm
        val resolvedName = peerName.trim().takeIf { it.isNotBlank() && it != peerPhone }
            ?: matchedOnline?.name
            ?: norm
        val isLocalRadarPeer = norm.startsWith("bt_") || norm.startsWith("offline_")
        AppConnectionManager.activeChatPeerPhone = norm

        // Instant 0ms UI transition with warm L1 cache (zero main-thread DB/crypto blocking)
        val cachedMsgs = storage.getCachedMessagesForPeer(norm)
        _uiState.update {
            it.copy(
                openChatPeerPhone = norm,
                openChatPeerName = resolvedName,
                activeThreadMessages = cachedMsgs,
                hasMoreOlderMessages = false,
                pinnedMessageId = null,
                activeChatSafetyNumber = null,
                isActiveChatE2ee = false
            )
        }

        // Hydrate full page, read receipts, notifications & safety number asynchronously on IO
        viewModelScope.launch(Dispatchers.IO) {
            val savedName = if (resolvedName == norm) {
                CallStorage.findSavedContactName(norm, storage.getSavedContactsMap()) ?: resolvedName
            } else resolvedName
            if (!isLocalRadarPeer && !CallStorage.phonesMatch(norm, _uiState.value.localUserId)) {
                storage.addSavedContact(norm, savedName)
                AppConnectionManager.sendSyncContacts(listOf(norm))
            }
            storage.markThreadRead(norm)
            CallNotificationManager.clearChatNotification(appContext, norm)
            CallNotificationManager.clearMissedCallNotification(appContext, norm)
            if (!isLocalRadarPeer) {
                AppConnectionManager.sendMessageRead(norm)
            }
            val totalCount = storage.countMessagesForPeer(norm)
            val msgs = storage.loadMessagesPage(norm, limit = 60)
            val pinnedId = storage.getPinnedMessageId(norm)
            val initialSafety = if (isLocalRadarPeer) null else crypto.computeSafetyNumber(norm)

            _uiState.update { st ->
                if (st.openChatPeerPhone == norm) {
                    st.copy(
                        openChatPeerName = savedName,
                        activeThreadMessages = msgs,
                        hasMoreOlderMessages = totalCount > msgs.size,
                        pinnedMessageId = pinnedId,
                        activeChatSafetyNumber = initialSafety,
                        isActiveChatE2ee = initialSafety != null
                    )
                } else st
            }
            AppConnectionManager.notifyMessagesChanged()

            if (!isLocalRadarPeer) {
                AppConnectionManager.fetchAndCachePeerPublicKey(appContext, norm) {
                    val updatedSafety = crypto.computeSafetyNumber(norm)
                    if (updatedSafety != null && _uiState.value.openChatPeerPhone == norm) {
                        _uiState.update {
                            it.copy(activeChatSafetyNumber = updatedSafety, isActiveChatE2ee = true)
                        }
                    }
                }
            }
        }
    }

    fun openSavedMessages() {
        val myPhone = _uiState.value.localUserId
        if (myPhone.isNotBlank()) {
            openChat(myPhone, "الرسائل المحفوظة")
        }
    }

    fun closeChat() {
        val peer = _uiState.value.openChatPeerPhone
        if (peer != null) {
            AppConnectionManager.sendTyping(peer, false)
        }
        voiceNoteManager.cancelRecording()
        voiceNoteManager.stopPlayback()
        AppConnectionManager.activeChatPeerPhone = null
        _uiState.update {
            it.copy(
                openChatPeerPhone = null,
                openChatPeerName = "",
                activeThreadMessages = emptyList(),
                pinnedMessageId = null,
                isRecordingVoice = false,
                playingVoiceMsgId = null,
                activeChatSafetyNumber = null,
                isActiveChatE2ee = false
            )
        }
    }

    fun sendDirectMessage(
        text: String,
        replyToId: String? = null,
        replyToPreview: String? = null
    ) {
        val clean = text.trim()
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        if (clean.isEmpty()) return

        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val ttl = _uiState.value.selfDestructSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val isSelfChat = CallStorage.normalizePhone(peerPhone) == CallStorage.normalizePhone(_uiState.value.localUserId)

        val message = DirectMessage(
            id = msgId,
            peerPhone = peerPhone,
            peerName = peerName,
            text = clean,
            isFromMe = true,
            kind = MessageKind.TEXT,
            replyToId = replyToId,
            replyToPreview = replyToPreview,
            expiresAtMillis = expiresAt,
            timestampMillis = now,
            isDelivered = isSelfChat,
            isRead = isSelfChat
        )
        // Instant 0ms optimistic UI update so the sent bubble appears immediately without lag
        _uiState.update { st ->
            if (st.openChatPeerPhone == peerPhone) {
                st.copy(activeThreadMessages = (st.activeThreadMessages + message).distinctBy { it.id })
            } else st
        }

        // Persist to SQLite + encrypt + transmit asynchronously on Dispatchers.IO
        viewModelScope.launch(Dispatchers.IO) {
            storage.insertDirectMessageFast(message)
            storage.setChatDraft(peerPhone, "")
            if (!isSelfChat) {
                AppConnectionManager.sendTyping(peerPhone, false)
                AppConnectionManager.sendEncryptedDirectMessage(
                    context = appContext,
                    id = msgId,
                    toUserId = peerPhone,
                    plainText = clean,
                    timestamp = now,
                    kind = MessageKind.TEXT,
                    replyToId = replyToId,
                    replyToPreview = replyToPreview,
                    expiresAt = expiresAt
                )
            }
            AppConnectionManager.notifyMessagesChanged()
        }
    }

    fun stageImageForConfirm(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val (name, size) = FileMediaHelper.inspectUriMeta(appContext, uri, "صورة من المعرض")
            val preview = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
            }.getOrNull()
            _uiState.update {
                it.copy(
                    pendingAttachment = PendingAttachment(
                        kind = MessageKind.IMAGE,
                        displayName = name,
                        sizeLabel = FileMediaHelper.formatSize(size),
                        previewBitmap = preview,
                        uri = uri
                    )
                )
            }
        }
    }

    fun stageCameraBitmapForConfirm(bitmap: Bitmap) {
        _uiState.update {
            it.copy(
                pendingAttachment = PendingAttachment(
                    kind = MessageKind.IMAGE,
                    displayName = "صورة ملتقطة بالكاميرا",
                    sizeLabel = "جاهزة للتشفير",
                    previewBitmap = bitmap,
                    cameraBitmap = bitmap
                )
            )
        }
    }

    fun stageVideoForConfirm(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val (name, size) = FileMediaHelper.inspectUriMeta(appContext, uri, "مقطع فيديو")
            val thumb = FileMediaHelper.extractVideoThumbnail(appContext, uri)
            _uiState.update {
                it.copy(
                    pendingAttachment = PendingAttachment(
                        kind = MessageKind.VIDEO,
                        displayName = name,
                        sizeLabel = FileMediaHelper.formatSize(size),
                        previewBitmap = thumb,
                        uri = uri
                    )
                )
            }
        }
    }

    fun stageFileForConfirm(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val (name, size) = FileMediaHelper.inspectUriMeta(appContext, uri, "مستند")
            _uiState.update {
                it.copy(
                    pendingAttachment = PendingAttachment(
                        kind = MessageKind.FILE,
                        displayName = name,
                        sizeLabel = FileMediaHelper.formatSize(size),
                        uri = uri
                    )
                )
            }
        }
    }

    fun cancelPendingAttachment() {
        voiceNoteManager.stopPlayback()
        _uiState.update { it.copy(pendingAttachment = null, playingVoiceMsgId = null) }
    }

    fun previewPendingVoice() {
        val pending = _uiState.value.pendingAttachment ?: return
        val b64 = pending.voiceBase64 ?: return
        val previewId = "__pending_voice__"
        if (_uiState.value.playingVoiceMsgId == previewId) {
            voiceNoteManager.stopPlayback()
            _uiState.update { it.copy(playingVoiceMsgId = null) }
        } else {
            _uiState.update { it.copy(playingVoiceMsgId = previewId) }
            voiceNoteManager.playBase64Audio(b64) {
                _uiState.update { it.copy(playingVoiceMsgId = null) }
            }
        }
    }

    fun confirmSendPendingAttachment() {
        val pending = _uiState.value.pendingAttachment ?: return
        voiceNoteManager.stopPlayback()
        _uiState.update { it.copy(pendingAttachment = null, playingVoiceMsgId = null) }
        when (pending.kind) {
            MessageKind.IMAGE -> {
                if (pending.cameraBitmap != null) sendCameraBitmap(pending.cameraBitmap)
                else if (pending.uri != null) sendImageMessage(pending.uri)
            }
            MessageKind.VIDEO -> pending.uri?.let { sendVideoMessage(it) }
            MessageKind.FILE -> pending.uri?.let { sendFileMessage(it) }
            MessageKind.VOICE -> {
                val b64 = pending.voiceBase64 ?: return
                sendConfirmedVoiceNote(b64, pending.voiceDurationSec)
            }
            MessageKind.TEXT, MessageKind.LOCATION, MessageKind.CONTACT -> {}
        }
    }

    fun cancelAttachmentUpload(messageId: String) {
        com.example.webrtccall.media.EncryptedChunkedMediaClient.cancelUpload(messageId)
        _uiState.update {
            it.copy(
                uploadingMessageIds = it.uploadingMessageIds - messageId,
                uploadProgressMap = it.uploadProgressMap - messageId,
                activeThreadMessages = it.activeThreadMessages.filterNot { m -> m.id == messageId }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            storage.deleteDirectMessage(messageId)
            AppConnectionManager.notifyMessagesChanged()
        }
    }

    fun sendImageMessage(uri: Uri) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val ttl = _uiState.value.selfDestructSeconds
        val expiresAt = if (ttl > 0) now + ttl * 1000L else null
        val isSelfChat = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
        _uiState.update {
            it.copy(
                uploadingMessageIds = it.uploadingMessageIds + msgId,
                uploadProgressMap = it.uploadProgressMap + (msgId to 5)
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val base64 = ImageMediaHelper.compressUriToBase64(appContext, uri) ?: return@launch
                if (com.example.webrtccall.media.EncryptedChunkedMediaClient.isCancelled(msgId)) return@launch
                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to 18)) }
                val storedRef = EncryptedMediaStore.saveBase64AsEncryptedFile(appContext, msgId, base64)
                val msg = DirectMessage(
                    id = msgId,
                    peerPhone = peerPhone,
                    peerName = peerName,
                    text = storedRef,
                    isFromMe = true,
                    kind = MessageKind.IMAGE,
                    expiresAtMillis = expiresAt,
                    timestampMillis = now,
                    isDelivered = isSelfChat,
                    isRead = isSelfChat
                )
                storage.insertDirectMessageFast(msg)
                _uiState.update { st ->
                    if (st.openChatPeerPhone == peerPhone) {
                        st.copy(activeThreadMessages = (st.activeThreadMessages + msg).distinctBy { it.id })
                    } else st
                }
                AppConnectionManager.notifyMessagesChanged()
                if (!isSelfChat) {
                    com.example.webrtccall.media.EncryptedChunkedMediaClient.initDiskPersistence(appContext)
                    val rawBytes = runCatching { android.util.Base64.decode(base64, android.util.Base64.NO_WRAP) }.getOrNull()
                    val uploadedDesc = if (rawBytes != null && rawBytes.size > 48 * 1024 && !peerPhone.startsWith("bt_") && !peerPhone.startsWith("offline_")) {
                        com.example.webrtccall.media.EncryptedChunkedMediaClient.encryptAndUpload(
                            serverBaseUrl = com.example.webrtccall.BuildConfig.SIGNALING_URL,
                            plainBytes = rawBytes,
                            messageId = msgId,
                            onProgress = { pct ->
                                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to pct)) }
                            },
                            onPausedOffline = { pct ->
                                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to pct)) }
                            }
                        )
                    } else null
                    if (com.example.webrtccall.media.EncryptedChunkedMediaClient.isCancelled(msgId)) return@launch
                    val wirePayload = if (uploadedDesc != null) {
                        com.example.webrtccall.media.EncryptedChunkedMediaClient.encodePointer(uploadedDesc, "image.jpg", "image/jpeg")
                    } else base64
                    AppConnectionManager.sendEncryptedDirectMessage(
                        context = appContext,
                        id = msgId,
                        toUserId = peerPhone,
                        plainText = wirePayload,
                        timestamp = now,
                        kind = MessageKind.IMAGE,
                        expiresAt = expiresAt
                    )
                }
                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to 100)) }
            } finally {
                _uiState.update {
                    it.copy(
                        uploadingMessageIds = it.uploadingMessageIds - msgId,
                        uploadProgressMap = it.uploadProgressMap - msgId
                    )
                }
            }
        }
    }

    fun sendCameraBitmap(bitmap: Bitmap) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val msgId = UUID.randomUUID().toString()
        _uiState.update { it.copy(uploadingMessageIds = it.uploadingMessageIds + msgId) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val base64 = ImageMediaHelper.compressBitmapToBase64(bitmap) ?: return@launch
                val now = System.currentTimeMillis()
                val ttl = _uiState.value.selfDestructSeconds
                val expiresAt = if (ttl > 0) now + ttl * 1000L else null
                val isSelfChat = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
                val storedRef = EncryptedMediaStore.saveBase64AsEncryptedFile(appContext, msgId, base64)
                storage.addDirectMessage(
                    DirectMessage(
                        id = msgId,
                        peerPhone = peerPhone,
                        peerName = peerName,
                        text = storedRef,
                        isFromMe = true,
                        kind = MessageKind.IMAGE,
                        expiresAtMillis = expiresAt,
                        timestampMillis = now,
                        isDelivered = isSelfChat,
                        isRead = isSelfChat
                    )
                )
                AppConnectionManager.notifyMessagesChanged()
                if (!isSelfChat) {
                    AppConnectionManager.sendEncryptedDirectMessage(
                        context = appContext,
                        id = msgId,
                        toUserId = peerPhone,
                        plainText = base64,
                        timestamp = now,
                        kind = MessageKind.IMAGE,
                        expiresAt = expiresAt
                    )
                }
            } finally {
                _uiState.update { it.copy(uploadingMessageIds = it.uploadingMessageIds - msgId) }
            }
        }
    }

    fun sendVideoMessage(uri: Uri) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val msgId = UUID.randomUUID().toString()
        _uiState.update { it.copy(uploadingMessageIds = it.uploadingMessageIds + msgId) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pair = FileMediaHelper.readUriAsWirePayload(appContext, uri)
                if (pair == null) {
                    _uiState.update { it.copy(statusMessage = WaslLocale.t("الفيديو أكبر من الحد المسموح (25 MB)", "Video exceeds 25 MB limit")) }
                    return@launch
                }
                val (wireJson, _) = pair
                val now = System.currentTimeMillis()
                val ttl = _uiState.value.selfDestructSeconds
                val expiresAt = if (ttl > 0) now + ttl * 1000L else null
                val isSelfChat = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
                val localRef = FileMediaHelper.persistIncomingWirePayload(appContext, msgId, wireJson)

                storage.insertDirectMessageFast(
                    DirectMessage(
                        id = msgId,
                        peerPhone = peerPhone,
                        peerName = peerName,
                        text = localRef,
                        isFromMe = true,
                        kind = MessageKind.VIDEO,
                        expiresAtMillis = expiresAt,
                        timestampMillis = now,
                        isDelivered = isSelfChat,
                        isRead = isSelfChat
                    )
                )
                AppConnectionManager.notifyMessagesChanged()
                if (!isSelfChat) {
                    com.example.webrtccall.media.EncryptedChunkedMediaClient.initDiskPersistence(appContext)
                    val wireBytes = wireJson.toByteArray(Charsets.UTF_8)
                    val uploadedDesc = if (wireBytes.size > 48 * 1024 && !peerPhone.startsWith("bt_") && !peerPhone.startsWith("offline_")) {
                        com.example.webrtccall.media.EncryptedChunkedMediaClient.encryptAndUpload(
                            serverBaseUrl = com.example.webrtccall.BuildConfig.SIGNALING_URL,
                            plainBytes = wireBytes,
                            messageId = msgId,
                            onProgress = { pct ->
                                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to pct)) }
                            },
                            onPausedOffline = { pct ->
                                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to pct)) }
                            }
                        )
                    } else null
                    if (com.example.webrtccall.media.EncryptedChunkedMediaClient.isCancelled(msgId)) return@launch
                    val finalPayload = if (uploadedDesc != null) {
                        com.example.webrtccall.media.EncryptedChunkedMediaClient.encodePointer(uploadedDesc, "video.mp4", "video/mp4")
                    } else wireJson
                    AppConnectionManager.sendEncryptedDirectMessage(
                        context = appContext,
                        id = msgId,
                        toUserId = peerPhone,
                        plainText = finalPayload,
                        timestamp = now,
                        kind = MessageKind.VIDEO,
                        expiresAt = expiresAt
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        uploadingMessageIds = it.uploadingMessageIds - msgId,
                        uploadProgressMap = it.uploadProgressMap - msgId
                    )
                }
            }
        }
    }

    fun sendFileMessage(uri: Uri) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val msgId = UUID.randomUUID().toString()
        _uiState.update { it.copy(uploadingMessageIds = it.uploadingMessageIds + msgId) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pair = FileMediaHelper.readUriAsWirePayload(appContext, uri)
                if (pair == null) {
                    _uiState.update { it.copy(statusMessage = WaslLocale.t("تعذّر إرسال الملف (الحد الأقصى 25 MB)", "File exceeds 25 MB limit")) }
                    return@launch
                }
                val (wireJson, _) = pair
                val now = System.currentTimeMillis()
                val ttl = _uiState.value.selfDestructSeconds
                val expiresAt = if (ttl > 0) now + ttl * 1000L else null
                val isSelfChat = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
                val localRef = FileMediaHelper.persistIncomingWirePayload(appContext, msgId, wireJson)

                storage.insertDirectMessageFast(
                    DirectMessage(
                        id = msgId,
                        peerPhone = peerPhone,
                        peerName = peerName,
                        text = localRef,
                        isFromMe = true,
                        kind = MessageKind.FILE,
                        expiresAtMillis = expiresAt,
                        timestampMillis = now,
                        isDelivered = isSelfChat,
                        isRead = isSelfChat
                    )
                )
                AppConnectionManager.notifyMessagesChanged()
                if (!isSelfChat) {
                    com.example.webrtccall.media.EncryptedChunkedMediaClient.initDiskPersistence(appContext)
                    val wireBytes = wireJson.toByteArray(Charsets.UTF_8)
                    val uploadedDesc = if (wireBytes.size > 48 * 1024 && !peerPhone.startsWith("bt_") && !peerPhone.startsWith("offline_")) {
                        com.example.webrtccall.media.EncryptedChunkedMediaClient.encryptAndUpload(
                            serverBaseUrl = com.example.webrtccall.BuildConfig.SIGNALING_URL,
                            plainBytes = wireBytes,
                            messageId = msgId,
                            onProgress = { pct ->
                                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to pct)) }
                            },
                            onPausedOffline = { pct ->
                                _uiState.update { it.copy(uploadProgressMap = it.uploadProgressMap + (msgId to pct)) }
                            }
                        )
                    } else null
                    if (com.example.webrtccall.media.EncryptedChunkedMediaClient.isCancelled(msgId)) return@launch
                    val finalPayload = if (uploadedDesc != null) {
                        com.example.webrtccall.media.EncryptedChunkedMediaClient.encodePointer(uploadedDesc, "file", "application/octet-stream")
                    } else wireJson
                    AppConnectionManager.sendEncryptedDirectMessage(
                        context = appContext,
                        id = msgId,
                        toUserId = peerPhone,
                        plainText = finalPayload,
                        timestamp = now,
                        kind = MessageKind.FILE,
                        expiresAt = expiresAt
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        uploadingMessageIds = it.uploadingMessageIds - msgId,
                        uploadProgressMap = it.uploadProgressMap - msgId
                    )
                }
            }
        }
    }

    private fun sendConfirmedVoiceNote(base64Audio: String, durationSec: Int) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val msgId = UUID.randomUUID().toString()
        _uiState.update { it.copy(uploadingMessageIds = it.uploadingMessageIds + msgId) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val ttl = _uiState.value.selfDestructSeconds
                val expiresAt = if (ttl > 0) now + ttl * 1000L else null
                val isSelfChat = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
                val storedRef = EncryptedMediaStore.saveBase64AsEncryptedFile(appContext, msgId, base64Audio)
                storage.addDirectMessage(
                    DirectMessage(
                        id = msgId,
                        peerPhone = peerPhone,
                        peerName = peerName,
                        text = storedRef,
                        isFromMe = true,
                        kind = MessageKind.VOICE,
                        expiresAtMillis = expiresAt,
                        durationSec = durationSec,
                        timestampMillis = now,
                        isDelivered = isSelfChat,
                        isRead = isSelfChat
                    )
                )
                AppConnectionManager.notifyMessagesChanged()
                if (!isSelfChat) {
                    AppConnectionManager.sendEncryptedDirectMessage(
                        context = appContext,
                        id = msgId,
                        toUserId = peerPhone,
                        plainText = base64Audio,
                        timestamp = now,
                        kind = MessageKind.VOICE,
                        expiresAt = expiresAt,
                        durationSec = durationSec
                    )
                }
            } finally {
                _uiState.update { it.copy(uploadingMessageIds = it.uploadingMessageIds - msgId) }
            }
        }
    }

    fun forwardMessage(source: DirectMessage, targetPhone: String, targetName: String) {
        val normTarget = CallStorage.normalizePhone(targetPhone)
        if (normTarget.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val msgId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val isSelfChat = CallStorage.phonesMatch(normTarget, _uiState.value.localUserId)
            val resolvedName = targetName.ifBlank { normTarget }

            val wirePayload: String? = when (source.kind) {
                MessageKind.TEXT -> "↪️ ${source.text}"
                MessageKind.LOCATION, MessageKind.CONTACT -> source.text
                MessageKind.IMAGE, MessageKind.VOICE -> {
                    EncryptedMediaStore.readDecryptedBytes(appContext, source.text)?.let {
                        Base64.encodeToString(it, Base64.NO_WRAP)
                    }
                }
                MessageKind.FILE, MessageKind.VIDEO -> {
                    val meta = FileMediaHelper.parseLocalRef(source.text)
                    val bytes = meta?.let { EncryptedMediaStore.readDecryptedBytes(appContext, it.storedRef) }
                    if (meta != null && bytes != null) {
                        JSONObject().apply {
                            put("name", meta.name)
                            put("mime", meta.mime)
                            put("size", meta.sizeBytes)
                            put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
                        }.toString()
                    } else null
                }
            }
            if (wirePayload == null) return@launch

            val localBody = when (source.kind) {
                MessageKind.TEXT, MessageKind.LOCATION, MessageKind.CONTACT -> wirePayload
                MessageKind.IMAGE, MessageKind.VOICE ->
                    EncryptedMediaStore.saveBase64AsEncryptedFile(appContext, msgId, wirePayload)
                MessageKind.FILE, MessageKind.VIDEO ->
                    FileMediaHelper.persistIncomingWirePayload(appContext, msgId, wirePayload)
            }

            storage.addDirectMessage(
                DirectMessage(
                    id = msgId,
                    peerPhone = normTarget,
                    peerName = resolvedName,
                    text = localBody,
                    isFromMe = true,
                    kind = source.kind,
                    durationSec = source.durationSec,
                    timestampMillis = now,
                    isDelivered = isSelfChat,
                    isRead = isSelfChat
                )
            )
            if (!isSelfChat) {
                AppConnectionManager.sendEncryptedDirectMessage(
                    context = appContext,
                    id = msgId,
                    toUserId = normTarget,
                    plainText = wirePayload,
                    timestamp = now,
                    kind = source.kind,
                    durationSec = source.durationSec
                )
            }
            AppConnectionManager.notifyMessagesChanged()
            _uiState.update { it.copy(statusMessage = "تمت إعادة توجيه الرسالة إلى $resolvedName") }
        }
    }

    private var voiceRecordingTimerJob: Job? = null

    fun toggleVoiceRecording() {
        if (!_uiState.value.isRecordingVoice) {
            val started = voiceNoteManager.startRecording()
            _uiState.update { it.copy(isRecordingVoice = started, voiceRecordingSeconds = 0) }
            if (started) {
                voiceRecordingTimerJob?.cancel()
                voiceRecordingTimerJob = viewModelScope.launch {
                    var secs = 0
                    while (_uiState.value.isRecordingVoice) {
                        delay(1000L)
                        secs++
                        _uiState.update { it.copy(voiceRecordingSeconds = secs) }
                    }
                }
            }
        } else {
            voiceRecordingTimerJob?.cancel()
            _uiState.update { it.copy(isRecordingVoice = false, voiceRecordingSeconds = 0) }
            val result = voiceNoteManager.stopAndEncode() ?: return
            val (base64Audio, durationSec) = result
            _uiState.update {
                it.copy(
                    pendingAttachment = PendingAttachment(
                        kind = MessageKind.VOICE,
                        displayName = "تسجيل صوتي (${durationSec} ثانية)",
                        sizeLabel = "جاهز للمعاينة والإرسال",
                        voiceBase64 = base64Audio,
                        voiceDurationSec = durationSec
                    )
                )
            }
        }
    }

    fun togglePlayVoiceNote(messageId: String, storedRef: String) {
        if (_uiState.value.playingVoiceMsgId == messageId) {
            voiceProgressJob?.cancel()
            voiceNoteManager.stopPlayback()
            proximityManager.setEnabled(false)
            _uiState.update { it.copy(playingVoiceMsgId = null, voicePlaybackProgress = 0f) }
        } else {
            val speed = _uiState.value.voicePlaybackSpeed
            _uiState.update { it.copy(playingVoiceMsgId = messageId, voicePlaybackProgress = 0f) }
            proximityManager.setEnabled(true)
            voiceNoteManager.playStoredAudio(storedRef, speed = speed) {
                voiceProgressJob?.cancel()
                val msgs = _uiState.value.activeThreadMessages
                val curIdx = msgs.indexOfFirst { it.id == messageId }
                val nextVoice = if (curIdx >= 0) msgs.getOrNull(curIdx + 1)?.takeIf { it.kind == MessageKind.VOICE } else null
                if (nextVoice != null) {
                    // Auto-play next consecutive voice note seamlessly
                    togglePlayVoiceNote(nextVoice.id, nextVoice.text)
                } else {
                    proximityManager.setEnabled(false)
                    _uiState.update { it.copy(playingVoiceMsgId = null, voicePlaybackProgress = 0f) }
                }
            }
            voiceProgressJob?.cancel()
            voiceProgressJob = viewModelScope.launch {
                while (isActive && _uiState.value.playingVoiceMsgId == messageId) {
                    delay(120L)
                    _uiState.update { it.copy(voicePlaybackProgress = voiceNoteManager.getPlaybackProgress()) }
                }
            }
        }
    }

    fun editMessage(messageId: String, newText: String) {
        val clean = newText.trim()
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        if (clean.isEmpty()) return
        storage.editDirectMessage(messageId, clean)
        AppConnectionManager.sendEncryptedEditMessage(appContext, peerPhone, messageId, clean)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun deleteMessage(messageId: String, forEveryone: Boolean) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        _uiState.value.activeThreadMessages.firstOrNull { it.id == messageId }?.let {
            EncryptedMediaStore.deleteIfFileRef(appContext, it.text)
        }
        storage.deleteDirectMessage(messageId)
        if (forEveryone) {
            AppConnectionManager.sendDeleteMessage(peerPhone, messageId)
        }
        AppConnectionManager.notifyMessagesChanged()
    }

    fun reactToMessage(messageId: String, emoji: String) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        storage.reactDirectMessage(messageId, emoji)
        AppConnectionManager.sendReactMessage(peerPhone, messageId, emoji)
        AppConnectionManager.notifyMessagesChanged()
    }

    fun pinMessage(messageId: String?) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        storage.setPinnedMessageId(peerPhone, messageId)
        _uiState.update { it.copy(pinnedMessageId = messageId) }
    }

    fun setSelfDestructSeconds(seconds: Int) {
        _uiState.update { it.copy(selfDestructSeconds = seconds) }
    }

    fun addContactByPhone(rawPhone: String, rawName: String) {
        val norm = CallStorage.normalizePhone(rawPhone)
        val core = CallStorage.phoneCoreKey(norm)
        if (core.length < 7) {
            _uiState.update { it.copy(statusMessage = "يرجى إدخال رقم جوال صحيح (7 أرقام على الأقل)") }
            return
        }
        if (CallStorage.phonesMatch(norm, storage.getUserId())) {
            _uiState.update { it.copy(statusMessage = "هذا رقمك الشخصي بالفعل") }
            return
        }
        val name = rawName.trim().ifBlank { norm }
        storage.addSavedContact(norm, name)
        _uiState.update { it.copy(isSyncingContacts = true) }
        AppConnectionManager.sendSyncContacts(storage.getAllKnownPeerPhones())
        AppConnectionManager.notifyMessagesChanged()
        _uiState.update { it.copy(statusMessage = "تم حفظ $name وجارٍ فحص انضمامه إلى وَصل...") }
    }

    fun syncDeviceContacts() {
        _uiState.update {
            it.copy(
                isSyncingContacts = true,
                statusMessage = WaslLocale.t(
                    "جارٍ مزامنة كامل دفتر الهاتف مع وَصل...",
                    "Syncing full phonebook with Wasl..."
                )
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val myPhone = storage.getUserId()
            val phoneMap = runCatching {
                val map = linkedMapOf<String, String>()
                val coreToPhone = hashMapOf<String, String>()
                val cursor = appContext.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
                )
                cursor?.use { c ->
                    val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (c.moveToNext()) {
                        val name = c.getString(nameIdx).orEmpty().trim()
                        val phone = CallStorage.normalizePhone(c.getString(numIdx).orEmpty())
                        val core = CallStorage.phoneCoreKey(phone)
                        if (core.length >= 7 && !CallStorage.phonesMatch(phone, myPhone)) {
                            val existingPhone = coreToPhone[core]
                            if (existingPhone == null) {
                                coreToPhone[core] = phone
                                map[phone] = name.ifBlank { phone }
                            } else if (name.isNotBlank() && (map[existingPhone].isNullOrBlank() || map[existingPhone] == existingPhone)) {
                                map[existingPhone] = name
                            }
                        }
                    }
                }
                map
            }.getOrDefault(emptyMap())

            if (phoneMap.isNotEmpty()) {
                storage.mergeSavedContacts(phoneMap)
                // Batch contact discovery in 250-contact chunks so even 3,000+ contacts sync smoothly
                val allPhones = storage.getAllKnownPeerPhones()
                allPhones.chunked(250).forEach { batch ->
                    AppConnectionManager.sendSyncContacts(batch)
                    if (allPhones.size > 250) delay(120L)
                }
            }
            AppConnectionManager.notifyMessagesChanged()
            delay(450L)
            _uiState.update {
                it.copy(
                    syncedPhonebookCount = phoneMap.size,
                    isSyncingContacts = false,
                    statusMessage = if (phoneMap.isNotEmpty()) {
                        WaslLocale.t(
                            "تمت مزامنة ${phoneMap.size} جهة اتصال بالكامل ✓",
                            "Synced all ${phoneMap.size} contacts ✓"
                        )
                    } else {
                        WaslLocale.t(
                            "لم يتم العثور على أرقام في دفتر الهاتف أو لم يُمنح الإذن",
                            "No phonebook contacts found or permission not granted"
                        )
                    }
                )
            }
        }
    }

    // --- Theme, Security, App Lock & Block Controls ---

    fun toggleDarkTheme() {
        val next = !_uiState.value.isDarkTheme
        storage.setDarkTheme(next)
        _uiState.update { it.copy(isDarkTheme = next) }
    }

    fun setChatWallpaper(wallpaper: ChatWallpaper) {
        storage.setChatWallpaper(wallpaper)
        _uiState.update { it.copy(chatWallpaper = wallpaper) }
    }

    fun toggleScreenshotBlocked() {
        val next = !_uiState.value.isScreenshotBlocked
        storage.setScreenshotBlocked(next)
        _uiState.update { it.copy(isScreenshotBlocked = next) }
    }

    fun setAppPin(pin: String?) {
        crypto.setAppPin(pin)
        val enabled = crypto.isPinEnabled()
        _uiState.update { it.copy(isAppLockEnabled = enabled, isAppLocked = false) }
    }

    fun lockAppNow(): Boolean {
        if (!crypto.isPinEnabled()) return false
        _uiState.update { it.copy(isAppLocked = true) }
        return true
    }

    fun setAppPinAndLock(pin: String) {
        if (pin.length < 4) return
        crypto.setAppPin(pin)
        val enabled = crypto.isPinEnabled()
        _uiState.update { it.copy(isAppLockEnabled = enabled, isAppLocked = enabled) }
    }

    fun toggleHideNotificationPreview() {
        val next = !_uiState.value.hideNotificationPreview
        storage.setHideNotificationPreview(next)
        _uiState.update { it.copy(hideNotificationPreview = next) }
    }

    fun toggleWipeOnFailedPin() {
        val next = !_uiState.value.wipeOnFailedPin
        storage.setWipeOnFailedPin(next)
        _uiState.update { it.copy(wipeOnFailedPin = next) }
    }

    fun setDuressPin(pin: String?) {
        crypto.setDuressPin(pin)
        _uiState.update {
            it.copy(
                isDuressPinEnabled = crypto.isDuressPinEnabled(),
                statusMessage = if (pin.isNullOrBlank()) "تم إلغاء رمز الطوارئ" else "تم حفظ رمز الطوارئ بنجاح"
            )
        }
    }

    fun unlockWithPin(candidate: String): Boolean {
        if (crypto.isDuressPinMatch(candidate)) {
            storage.wipeSecretVaultAndSensitiveData()
            AppConnectionManager.notifyMessagesChanged()
            _uiState.update { it.copy(isAppLocked = false, isVaultUnlocked = false) }
            return true
        }
        val ok = crypto.verifyPin(candidate)
        if (ok) {
            _uiState.update { it.copy(isAppLocked = false) }
        } else if (storage.isWipeOnFailedPin() && crypto.getTotalConsecutivePinFails() >= 10) {
            storage.wipeSecretVaultAndSensitiveData()
            crypto.resetTotalConsecutivePinFails()
            AppConnectionManager.notifyMessagesChanged()
        }
        return ok
    }

    fun unlockWithBiometric() {
        _uiState.update { it.copy(isAppLocked = false) }
    }

    fun exportEncryptedBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = EncryptedBackupManager.exportToUri(appContext, uri, passphrase)
            val now = System.currentTimeMillis()
            if (result.isSuccess) {
                storage.setLastBackupTimestamp(now)
            }
            _uiState.update {
                it.copy(
                    lastBackupTimestamp = if (result.isSuccess) now else it.lastBackupTimestamp,
                    statusMessage = result.fold(
                        onSuccess = { count -> "تم تصدير النسخة الاحتياطية بنجاح ($count رسالة)" },
                        onFailure = { e -> "فشل التصدير: ${e.message ?: "خطأ غير متوقع"}" }
                    )
                )
            }
        }
    }

    fun importEncryptedBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = EncryptedBackupManager.importFromUri(appContext, uri, passphrase)
            if (result.isSuccess) {
                AppConnectionManager.notifyMessagesChanged()
                refreshStorageStats()
            }
            _uiState.update {
                it.copy(
                    callHistory = storage.loadCallHistory(),
                    localUserName = storage.getUserName().ifBlank { it.localUserName },
                    localUsername = storage.getUsername(),
                    localBio = storage.getBio(),
                    statusMessage = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { e -> "فشل الاستيراد: ${e.message ?: "كلمة المرور غير صحيحة"}" }
                    )
                )
            }
        }
    }

    fun getPinLockoutRemainingSeconds(): Long = crypto.getPinLockoutRemainingSeconds()

    fun getRemainingPinAttempts(): Int = crypto.getRemainingPinAttempts()

    fun blockUser(phone: String) {
        val updated = storage.blockPhone(phone)
        AppConnectionManager.sendBlockUser(phone)
        _uiState.update { it.copy(blockedPhones = updated) }
    }

    fun unblockUser(phone: String) {
        val updated = storage.unblockPhone(phone)
        AppConnectionManager.sendUnblockUser(phone)
        _uiState.update { it.copy(blockedPhones = updated) }
    }

    // --- Telegram-Style Profile Photos, Account Info & Privacy Rules ---

    fun addProfilePhoto(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val base64 = ImageMediaHelper.compressUriToBase64(appContext, uri, maxDim = 360) ?: return@launch
            val photoId = "pf_${System.currentTimeMillis()}"
            val storedRef = EncryptedMediaStore.saveBase64AsEncryptedFile(appContext, photoId, base64)
            val newItem = ProfilePhotoItem(id = photoId, storedRef = storedRef)
            val updated = (listOf(newItem) + storage.loadProfilePhotos()).take(10)
            storage.saveProfilePhotos(updated)
            storage.setActiveProfilePhotoId(photoId)
            _uiState.update {
                it.copy(profilePhotos = updated, activeProfilePhotoId = photoId)
            }
            AppConnectionManager.syncLocalProfileToServer(appContext)
        }
    }

    fun selectActiveProfilePhoto(photoId: String) {
        storage.setActiveProfilePhotoId(photoId)
        _uiState.update { it.copy(activeProfilePhotoId = photoId) }
        viewModelScope.launch(Dispatchers.IO) {
            AppConnectionManager.syncLocalProfileToServer(appContext)
        }
    }

    fun deleteProfilePhoto(photoId: String) {
        val current = storage.loadProfilePhotos()
        current.firstOrNull { it.id == photoId }?.let {
            EncryptedMediaStore.deleteIfFileRef(appContext, it.storedRef)
        }
        val remaining = current.filterNot { it.id == photoId }
        storage.saveProfilePhotos(remaining)
        val nextActive = if (_uiState.value.activeProfilePhotoId == photoId) {
            remaining.firstOrNull()?.id
        } else {
            _uiState.value.activeProfilePhotoId
        }
        storage.setActiveProfilePhotoId(nextActive)
        _uiState.update { it.copy(profilePhotos = remaining, activeProfilePhotoId = nextActive) }
        viewModelScope.launch(Dispatchers.IO) {
            AppConnectionManager.syncLocalProfileToServer(appContext)
        }
    }

    fun updateProfileInfo(name: String, username: String, bio: String) {
        storage.setUserName(name)
        storage.setUsername(username)
        storage.setBio(bio)
        _uiState.update {
            it.copy(localUserName = name, localUsername = username, localBio = bio)
        }
        viewModelScope.launch(Dispatchers.IO) {
            AppConnectionManager.syncLocalProfileToServer(appContext)
        }
    }

    fun setPhotoVisibility(v: PrivacyVisibility) {
        storage.setPhotoVisibility(v)
        _uiState.update { it.copy(photoVisibility = v) }
        viewModelScope.launch(Dispatchers.IO) { AppConnectionManager.syncLocalProfileToServer(appContext) }
    }

    fun setLastSeenVisibility(v: PrivacyVisibility) {
        storage.setLastSeenVisibility(v)
        _uiState.update { it.copy(lastSeenVisibility = v) }
        viewModelScope.launch(Dispatchers.IO) { AppConnectionManager.syncLocalProfileToServer(appContext) }
    }

    fun setPhoneVisibility(v: PrivacyVisibility) {
        storage.setPhoneVisibility(v)
        _uiState.update { it.copy(phoneVisibility = v) }
    }

    fun setCallVisibility(v: PrivacyVisibility) {
        storage.setCallVisibility(v)
        _uiState.update { it.copy(callVisibility = v) }
        viewModelScope.launch(Dispatchers.IO) { AppConnectionManager.syncLocalProfileToServer(appContext) }
    }

    fun toggleNotificationsEnabled() {
        val next = !_uiState.value.notificationsEnabled
        storage.setNotificationsEnabled(next)
        _uiState.update { it.copy(notificationsEnabled = next) }
    }

    fun setChatFontScale(scale: Float) {
        storage.setChatFontScale(scale)
        _uiState.update { it.copy(chatFontScale = scale) }
    }

    fun clearTempCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
            refreshStorageStats()
            _uiState.update { it.copy(statusMessage = "تم مسح الكاش المؤقت بنجاح") }
        }
    }

    fun clearLocalMediaFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val mediaDir = File(appContext.filesDir, "wasl_media")
                val profileRefs = storage.loadProfilePhotos().map { it.storedRef.removePrefix("FILE:") }.toSet()
                mediaDir.listFiles()?.forEach { f ->
                    val nameNoExt = f.nameWithoutExtension
                    if (nameNoExt !in profileRefs) {
                        f.delete()
                    }
                }
            }
            refreshStorageStats()
            _uiState.update { it.copy(statusMessage = "تم مسح ملفات الوسائط المحلية بنجاح") }
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val msgsCount = storage.loadAllMessages().size
            val mediaDir = File(appContext.filesDir, "wasl_media")
            val mediaFiles = mediaDir.listFiles()?.toList().orEmpty()
            val mediaBytes = mediaFiles.sumOf { it.length() }
            val cacheBytes = appContext.cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
            _uiState.update {
                it.copy(
                    storageStats = StorageUsageStats(
                        messagesCount = msgsCount,
                        mediaFilesCount = mediaFiles.size,
                        mediaSizeBytes = mediaBytes,
                        cacheSizeBytes = cacheBytes
                    )
                )
            }
        }
    }

    fun changePhoneNumber(newRawPhone: String): Boolean {
        val cleanPhone = CallStorage.normalizePhone(newRawPhone)
        if (cleanPhone.length < 7) {
            _uiState.update { it.copy(statusMessage = "يرجى إدخال رقم جوال صحيح مع المقدمة") }
            return false
        }
        val currentName = storage.getUserName().ifBlank { cleanPhone }
        storage.saveSession(cleanPhone, currentName)
        _uiState.update {
            it.copy(
                localUserId = cleanPhone,
                statusMessage = "تم تغيير رقم الجوال إلى $cleanPhone وإعادة الاتصال"
            )
        }
        startAlwaysOnSession(forceReconnect = true)
        return true
    }

    fun forceReconnectSync() {
        startAlwaysOnSession(forceReconnect = true)
        _uiState.update { it.copy(statusMessage = "جارٍ إعادة المزامنة مع خادم وَصل...") }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun computeShortKeyFingerprint(pubKeyBase64: String): String {
        if (pubKeyBase64.isBlank()) return "غير مهيّأ"
        return runCatching {
            val hash = MessageDigest.getInstance("SHA-256").digest(pubKeyBase64.toByteArray())
            hash.take(8).joinToString(":") { "%02X".format(it) }
        }.getOrDefault("ECDH-P256")
    }

    fun onChatTextTyping(hasText: Boolean) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val now = System.currentTimeMillis()
        if (hasText) {
            if (now - lastTypingSentAt >= 1200L) {
                lastTypingSentAt = now
                AppConnectionManager.sendTyping(peerPhone, true)
            }
            typingStopJob?.cancel()
            typingStopJob = viewModelScope.launch {
                delay(2500L)
                lastTypingSentAt = 0L
                AppConnectionManager.sendTyping(peerPhone, false)
            }
        } else {
            typingStopJob?.cancel()
            lastTypingSentAt = 0L
            AppConnectionManager.sendTyping(peerPhone, false)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearCallHistory() {
        storage.clearCallHistory()
        _uiState.update { it.copy(callHistory = emptyList()) }
    }

    // --- Voice & Video Calling ---

    fun startOutgoingCall(target: OnlineUser, callType: CallType) {
        val state = _uiState.value
        val callId = UUID.randomUUID().toString()
        val rawNorm = CallStorage.normalizePhone(target.userId)
        val matchedOnline = state.onlineUsers.firstOrNull { CallStorage.phonesMatch(it.userId, rawNorm) }
        val targetPhone = matchedOnline?.let { CallStorage.normalizePhone(it.userId) } ?: rawNorm
        val isLocalRadarPeer = targetPhone.startsWith("bt_") || targetPhone.startsWith("offline_")
        if (!isLocalRadarPeer) {
            if (state.internetStatus == com.example.webrtccall.model.InternetStatus.NO_INTERNET) {
                tonePlayer.playEndCallCue()
                _uiState.update { it.copy(statusMessage = "لا يوجد اتصال بالإنترنت — تحقق من الشبكة") }
                return
            }
            if (!state.isSocketConnected) {
                tonePlayer.playEndCallCue()
                _uiState.update { it.copy(statusMessage = "جاري الاتصال بالخادم — حاول بعد لحظة") }
                return
            }
        }
        val targetDisplayName = target.name.takeIf { it.isNotBlank() && it != target.userId }
            ?: matchedOnline?.name
            ?: targetPhone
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
                phase = CallPhase.OUTGOING_CALLING,
                callId = callId,
                remoteUserId = targetPhone,
                remoteUserName = targetDisplayName,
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
                connectionQualityLabel = "جاري الاتصال...",
                securityCode = null,
                chatMessages = emptyList(),
                unreadChatCount = 0,
                isChatOpen = false,
                statusMessage = null
            )
        }

        // Ringback starts ONLY when remote device confirms ringing via call-ringing
        startRingingTimeout(isOutgoing = true, info = null)

        AppConnectionManager.sendCallRequest(
            callId = callId,
            callerId = state.localUserId,
            callerName = state.localUserName,
            calleeId = targetPhone,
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

        if (AppConnectionManager.isSocketConnected()) {
            AppConnectionManager.sendAcceptCall(callId, callerId, _uiState.value.localUserId)
        } else {
            pendingAcceptCall = IncomingCallInfo(callId, callerId, callerName, callType)
            startAlwaysOnSession(forceReconnect = true)
        }
    }

    fun rejectIncomingCall(callId: String, callerId: String) {
        ringTimeoutJob?.cancel()
        CallNotificationManager.cancelIncomingNotification(appContext)
        if (_uiState.value.remoteUserId != null) {
            recordCallHistory(CallDirection.REJECTED)
        }
        AppConnectionManager.sendRejectCall(callId, callerId, _uiState.value.localUserId)
        cleanupCall(null)
    }

    fun endCall() {
        val state = _uiState.value
        if (!isDemoCall && state.callId != null && state.remoteUserId != null) {
            recordCallHistory(currentCallDirection ?: CallDirection.OUTGOING)
            AppConnectionManager.sendEndCall(state.callId, state.remoteUserId)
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
        AppConnectionManager.sendUpgradeToVideo(targetId, callId)
        webRtcClient.createOffer(iceRestart = false) { offer ->
            AppConnectionManager.sendOffer(targetId, callId, offer, renegotiate = true)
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
        _uiState.update {
            it.copy(
                isIceRestarting = true,
                connectionQualityLabel = "إعادة ربط المكالمة...",
                statusMessage = "تغيّرت الشبكة — جارٍ إعادة ربط المكالمة تلقائيًا..."
            )
        }
        webRtcClient.createOffer(iceRestart = true) { offer ->
            AppConnectionManager.sendOffer(targetId, callId, offer, renegotiate = true)
        }
    }

    fun loadMoreOlderMessages() {
        val peer = _uiState.value.openChatPeerPhone ?: return
        val current = _uiState.value.activeThreadMessages
        val oldestTs = current.firstOrNull()?.timestampMillis ?: return
        val older = storage.loadMessagesPage(peer, limit = 50, beforeTimestampMillis = oldestTs)
        if (older.isEmpty()) {
            _uiState.update { it.copy(hasMoreOlderMessages = false) }
            return
        }
        val merged = (older + current).distinctBy { it.id }
        val totalCount = storage.countMessagesForPeer(peer)
        _uiState.update {
            it.copy(
                activeThreadMessages = merged,
                hasMoreOlderMessages = totalCount > merged.size
            )
        }
    }

    fun sendEditedImageMessage(base64Webp: String, caption: String) {
        val peerPhone = _uiState.value.openChatPeerPhone ?: return
        val peerName = _uiState.value.openChatPeerName.ifBlank { peerPhone }
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val isSelf = CallStorage.phonesMatch(peerPhone, _uiState.value.localUserId)
        val storedRef = EncryptedMediaStore.saveBase64AsEncryptedFile(appContext, msgId, base64Webp)
        storage.addDirectMessage(
            DirectMessage(
                id = msgId,
                peerPhone = peerPhone,
                peerName = peerName,
                text = storedRef,
                isFromMe = true,
                kind = MessageKind.IMAGE,
                timestampMillis = now,
                isDelivered = isSelf,
                isRead = isSelf
            )
        )
        if (!isSelf) {
            AppConnectionManager.sendEncryptedDirectMessage(
                context = appContext,
                id = msgId,
                toUserId = peerPhone,
                plainText = base64Webp,
                timestamp = now,
                kind = MessageKind.IMAGE
            )
        }
        if (caption.isNotBlank()) {
            sendDirectMessage(caption, null, null)
        }
        AppConnectionManager.notifyMessagesChanged()
    }

    fun deleteMultipleMessages(ids: Set<String>) {
        val peer = _uiState.value.openChatPeerPhone ?: return
        ids.forEach { msgId ->
            storage.deleteDirectMessage(msgId)
            AppConnectionManager.sendDeleteMessage(peer, msgId)
        }
        AppConnectionManager.notifyMessagesChanged()
        _uiState.update { it.copy(statusMessage = "تم حذف ${ids.size} رسالة") }
    }

    fun forwardMultipleMessages(ids: Set<String>, targetPhone: String, targetName: String) {
        val msgs = _uiState.value.activeThreadMessages.filter { it.id in ids }
        val normTarget = CallStorage.normalizePhone(targetPhone)
        if (normTarget.isBlank() || msgs.isEmpty()) return
        msgs.forEach { msg ->
            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val payloadToSend = when (msg.kind) {
                MessageKind.IMAGE, MessageKind.VOICE, MessageKind.VIDEO, MessageKind.FILE ->
                    EncryptedMediaStore.readDecryptedBytes(appContext, msg.text)?.let {
                        android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP)
                    } ?: msg.text
                else -> msg.text
            }
            storage.addDirectMessage(
                DirectMessage(
                    id = newId,
                    peerPhone = normTarget,
                    peerName = targetName.ifBlank { normTarget },
                    text = msg.text,
                    isFromMe = true,
                    kind = msg.kind,
                    durationSec = msg.durationSec,
                    timestampMillis = now
                )
            )
            AppConnectionManager.sendEncryptedDirectMessage(
                context = appContext,
                id = newId,
                toUserId = normTarget,
                plainText = payloadToSend,
                timestamp = now,
                kind = msg.kind,
                durationSec = msg.durationSec
            )
        }
        AppConnectionManager.notifyMessagesChanged()
        _uiState.update { it.copy(statusMessage = "تم إعادة توجيه ${msgs.size} رسالة إلى $targetName") }
    }

    fun setLinkPreviewsEnabled(enabled: Boolean) {
        storage.setLinkPreviewsEnabled(enabled)
        _uiState.update { it.copy(linkPreviewsEnabled = enabled) }
    }

    fun setAdaptiveVideoBitrateEnabled(enabled: Boolean) {
        storage.setAdaptiveVideoBitrateEnabled(enabled)
        _uiState.update { it.copy(adaptiveVideoBitrateEnabled = enabled) }
    }

    fun togglePeerVerified(peerPhone: String, verified: Boolean) {
        val updated = storage.setPeerVerified(peerPhone, verified)
        _uiState.update {
            it.copy(
                verifiedPeers = updated,
                statusMessage = if (verified) "تم توثيق جهة الاتصال بنجاح" else "تم إلغاء التوثيق"
            )
        }
    }

    fun getSafetyNumberBundle(peerPhone: String): com.example.webrtccall.security.SafetyNumberHelper.SafetyNumberBundle {
        val norm = CallStorage.normalizePhone(peerPhone)
        val peerKey = crypto.getPeerPublicKey(norm)
        return com.example.webrtccall.security.SafetyNumberHelper.compute(
            myPhone = _uiState.value.localUserId,
            myPublicKeyB64 = crypto.getDevicePublicKeyBase64(),
            peerPhone = norm,
            peerPublicKeyB64 = peerKey
        )
    }

    fun setVaultPin(pin: String?) {
        storage.setVaultPin(pin)
        _uiState.update {
            it.copy(
                hasVaultPin = storage.hasVaultPin(),
                statusMessage = if (pin.isNullOrBlank()) "تم إلغاء رمز الخزنة المخفية" else "تم تعيين رمز الخزنة المخفية بنجاح"
            )
        }
    }

    fun unlockVaultWithPin(pin: String): Boolean {
        val ok = storage.verifyVaultPin(pin)
        if (ok) {
            _uiState.update { it.copy(isVaultUnlocked = true) }
        }
        return ok
    }

    fun lockVault() {
        _uiState.update { it.copy(isVaultUnlocked = false) }
    }

    fun requestActiveSessions() {
        AppConnectionManager.requestActiveSessions()
    }

    fun revokeSession(sessionId: String) {
        AppConnectionManager.revokeSession(sessionId)
        _uiState.update {
            it.copy(
                activeSessions = it.activeSessions.filterNot { s -> s.sessionId == sessionId },
                statusMessage = "تم إرسال أمر إنهاء الجلسة"
            )
        }
    }

    fun setBackupSchedule(mode: String) {
        storage.setBackupSchedule(mode)
        _uiState.update { it.copy(backupSchedule = mode) }
    }

    fun setUse24HourFormat(use24h: Boolean) {
        storage.setUse24HourFormat(use24h)
        _uiState.update { it.copy(use24HourFormat = use24h) }
    }

    fun setAppLanguage(lang: AppLanguage) {
        storage.setAppLanguage(lang)
        _uiState.update { it.copy(appLanguage = lang) }
    }

    fun setAccentPalette(palette: com.example.webrtccall.ui.theme.WaslAccentPalette) {
        storage.setAccentPalette(palette)
        _uiState.update { it.copy(accentPalette = palette) }
    }

    fun rotateOpaqueQrToken() {
        val fresh = storage.rotateOpaqueQrToken()
        AppConnectionManager.registerOpaqueQrToken(fresh)
        _uiState.update {
            it.copy(
                opaqueQrToken = fresh,
                statusMessage = "تم تجديد رمز QR الخاص بك وإلغاء الرمز السابق"
            )
        }
    }

    fun resolveQrLinkOrToken(rawInput: String) {
        val clean = rawInput.trim()
        if (clean.isBlank()) return
        val token = if (clean.contains("t=")) {
            clean.substringAfter("t=").substringBefore("&").trim()
        } else {
            clean
        }
        if (token.length < 10) {
            _uiState.update { it.copy(statusMessage = "رابط أو رمز QR غير صالح") }
            return
        }
        AppConnectionManager.resolveOpaqueQrToken(token)
        _uiState.update { it.copy(statusMessage = "جارٍ التحقق من رمز QR...") }
    }

    fun saveProxyConfig(enabled: Boolean, host: String, port: Int, type: String) {
        storage.saveProxyConfig(enabled, host, port, type)
        _uiState.update {
            it.copy(
                proxyEnabled = enabled,
                proxyHost = host.trim().ifBlank { "127.0.0.1" },
                proxyPort = port.coerceIn(1, 65535),
                proxyType = if (type.equals("HTTP", ignoreCase = true)) "HTTP" else "SOCKS5",
                statusMessage = if (enabled) "تم تفعيل البروكسي ($type • $host:$port) وإعادة الاتصال" else "تم إيقاف البروكسي والعودة للاتصال المباشر"
            )
        }
        AppConnectionManager.ensureConnected(appContext, forceReconnect = true)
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
            if (isOutgoing) {
                delay(14_000L)
                if (_uiState.value.phase == CallPhase.OUTGOING_CALLING) {
                    _uiState.update { it.copy(connectionQualityLabel = "تعذّر الوصول للجهاز...") }
                }
                delay((RING_TIMEOUT_MS - 14_000L).coerceAtLeast(10_000L))
            } else {
                delay(RING_TIMEOUT_MS)
            }
            val state = _uiState.value
            if (state.phase == CallPhase.OUTGOING_CALLING || state.phase == CallPhase.OUTGOING_RINGING || state.phase == CallPhase.INCOMING_RINGING) {
                if (isOutgoing && state.callId != null && state.remoteUserId != null) {
                    AppConnectionManager.sendEndCall(state.callId, state.remoteUserId)
                    recordCallHistory(CallDirection.MISSED)
                    tonePlayer.playEndCallCue()
                    cleanupCall(if (state.phase == CallPhase.OUTGOING_CALLING) "المستخدم غير متصل حالياً" else "لم يتم الرد")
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
            var lastAppliedQuality: NetworkQuality? = null
            while (isActive) {
                delay(3000L)
                webRtcClient.collectCallStats { rttMs, quality ->
                    if (_uiState.value.adaptiveVideoBitrateEnabled &&
                        _uiState.value.callType == CallType.VIDEO &&
                        quality != lastAppliedQuality
                    ) {
                        lastAppliedQuality = quality
                        webRtcClient.applyAdaptiveVideoBitrate(quality)
                    }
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
        // Insert an in-chat call summary card so call records appear neatly inside the conversation
        val cardPayload = "[WASL_CALL_CARD]|${state.callType.raw}|${direction.name}|${state.elapsedSeconds}"
        storage.addDirectMessage(
            DirectMessage(
                id = "call_${item.id}",
                peerPhone = remoteId,
                peerName = item.remoteUserName,
                text = cardPayload,
                isFromMe = direction == CallDirection.OUTGOING || isCallerSide,
                kind = MessageKind.TEXT,
                timestampMillis = item.timestampMillis,
                isDelivered = true,
                isRead = true
            )
        )
        AppConnectionManager.notifyMessagesChanged()
    }

    private fun notifyRemoteMediaState() {
        if (isDemoCall) return
        val state = _uiState.value
        val targetId = state.remoteUserId ?: return
        AppConnectionManager.sendMediaState(targetId, state.isMuted, state.isCameraOn)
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
        voiceNoteManager.release()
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
                isCallMinimized = false,
                callId = null,
                remoteUserId = null,
                remoteUserName = "",
                isMuted = false,
                isSpeakerOn = false,
                audioRoute = AudioOutputRoute.EARPIECE,
                isCameraOn = true,
                isFrontCamera = true,
                isScreenSharing = false,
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
        // NOTE: Do NOT disconnect AppConnectionManager or stop CallBackgroundService here!
        // The background service keeps Socket.IO alive so calls ring even after MainActivity closes.
        AppConnectionManager.setCallDelegate(null)
        AppConnectionManager.activeChatPeerPhone = null
        CallActionBus.setListener(null)
        tonePlayer.stop()
        voiceNoteManager.release()
        proximityManager.release()
        networkMonitor.stop()
        webRtcClient.release()
    }

    companion object {
        private const val TAG = "CallViewModel"
        private const val RING_TIMEOUT_MS = 35_000L
    }
}

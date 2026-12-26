package com.example.webrtccall.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.data.EncryptedMediaStore
import com.example.webrtccall.media.FileMediaHelper
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.GroupCallPeer
import com.example.webrtccall.model.IncomingCallInfo
import com.example.webrtccall.model.InternetStatus
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.PollOptionItem
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.model.StoryItem
import com.example.webrtccall.security.DeviceCryptoManager
import com.example.webrtccall.security.GroupCryptoManager
import com.example.webrtccall.signaling.SignalingClient
import java.net.URLEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Application-wide persistent Socket.IO connection manager.
 * Stays alive inside CallBackgroundService even when MainActivity is closed,
 * ensuring incoming calls ring immediately and chat messages arrive with notifications.
 */
object AppConnectionManager {

    interface CallEventDelegate {
        fun onIncomingCall(info: IncomingCallInfo)
        fun onCallRinging(callId: String, calleeId: String) {}
        fun onCallAccepted(callId: String, calleeId: String)
        fun onCallRejected(callId: String, reason: String)
        fun onCallBusy(callId: String)
        fun onCallUnavailable(callId: String, reason: String)
        fun onCallEnded(callId: String)
        fun onOfferReceived(fromUserId: String, sdp: SessionDescription)
        fun onAnswerReceived(fromUserId: String, sdp: SessionDescription)
        fun onIceCandidateReceived(fromUserId: String, candidate: IceCandidate)
        fun onRemoteMediaStateChanged(isMuted: Boolean, isCameraOn: Boolean)
        fun onUpgradeToVideoReceived(fromUserId: String, callId: String)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var signalingClient: SignalingClient? = null
    private var appContext: Context? = null
    private var cryptoManager: DeviceCryptoManager? = null
    private val inFlightKeyLookups = ConcurrentHashMap.newKeySet<String>()
    private var currentPhone: String = ""
    @Volatile
    private var currentAuthToken: String? = null

    fun getCurrentAuthToken(): String? = currentAuthToken

    @Volatile
    private var groupCrypto: GroupCryptoManager? = null

    private fun getGroupCrypto(context: Context): GroupCryptoManager {
        return groupCrypto ?: synchronized(this) {
            groupCrypto ?: GroupCryptoManager(context.applicationContext).also { groupCrypto = it }
        }
    }

    fun getCrypto(context: Context): DeviceCryptoManager {
        val existing = cryptoManager
        if (existing != null) return existing
        return DeviceCryptoManager(context.applicationContext).also { cryptoManager = it }
    }

    @Volatile
    private var callDelegate: CallEventDelegate? = null

    @Volatile
    var activeChatPeerPhone: String? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _internetStatus = MutableStateFlow(InternetStatus.CONNECTING)
    val internetStatus: StateFlow<InternetStatus> = _internetStatus.asStateFlow()

    private val _serverPingMs = MutableStateFlow<Int?>(null)
    val serverPingMs: StateFlow<Int?> = _serverPingMs.asStateFlow()

    private val _onlineUsers = MutableStateFlow<List<OnlineUser>>(emptyList())
    val onlineUsers: StateFlow<List<OnlineUser>> = _onlineUsers.asStateFlow()

    private val _activeSessions = MutableStateFlow<List<com.example.webrtccall.model.ActiveSessionItem>>(emptyList())
    val activeSessions: StateFlow<List<com.example.webrtccall.model.ActiveSessionItem>> = _activeSessions.asStateFlow()

    private val _serverProximityLinks = MutableStateFlow<List<WaslMeshProtocol.ProximityLinkItem>>(emptyList())
    val serverProximityLinks: StateFlow<List<WaslMeshProtocol.ProximityLinkItem>> = _serverProximityLinks.asStateFlow()

    private val _proximityGraphError = MutableStateFlow<String?>(null)
    val proximityGraphError: StateFlow<String?> = _proximityGraphError.asStateFlow()

    private val _networkSwitchEvent = MutableStateFlow(0L)
    val networkSwitchEvent: StateFlow<Long> = _networkSwitchEvent.asStateFlow()

    private var pingJob: Job? = null
    private var networkCallbackRegistered = false
    @Volatile
    private var hasSystemInternet = true

    private data class PendingOutgoingMessage(
        val id: String,
        val toUserId: String,
        val plainText: String,
        val timestamp: Long,
        val kind: MessageKind,
        val replyToId: String?,
        val replyToPreview: String?,
        val expiresAt: Long?,
        val durationSec: Int
    )

    private val pendingOutgoingQueue = java.util.Collections.synchronizedList(mutableListOf<PendingOutgoingMessage>())

    private fun startNetworkHealthWatcher(ctx: Context) {
        if (networkCallbackRegistered) return
        runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val activeCaps = cm.getNetworkCapabilities(cm.activeNetwork)
            hasSystemInternet = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            if (!hasSystemInternet) {
                _internetStatus.value = InternetStatus.NO_INTERNET
                _serverPingMs.value = null
            }

            val netCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val caps = cm.getNetworkCapabilities(network)
                    val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                    hasSystemInternet = validated
                    _networkSwitchEvent.value = System.currentTimeMillis()
                    if (_isConnected.value) {
                        signalingClient?.sendHealthPing()
                        signalingClient?.sendRequestPresenceRefresh()
                    } else {
                        _internetStatus.value = InternetStatus.CONNECTING
                        ensureConnected(ctx, forceReconnect = true)
                    }
                }

                override fun onLost(network: Network) {
                    val active = cm.activeNetwork
                    val caps = cm.getNetworkCapabilities(active)
                    val stillOnline = active != null &&
                        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    hasSystemInternet = stillOnline
                    if (!stillOnline) {
                        _internetStatus.value = InternetStatus.NO_INTERNET
                        _serverPingMs.value = null
                        val st = CallStorage(ctx)
                        if (st.isLoggedIn()) {
                            OfflineNearbyMeshManager.maybeAutoWakeWhenOffline(ctx, st.getUserName(), st.getUserId())
                        }
                    }
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val hasNet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    hasSystemInternet = hasNet
                    if (!hasNet) {
                        _internetStatus.value = InternetStatus.NO_INTERNET
                        _serverPingMs.value = null
                    } else if (_isConnected.value) {
                        val downKbps = caps.linkDownstreamBandwidthKbps
                        if (downKbps in 1..300) {
                            _internetStatus.value = InternetStatus.WEAK
                        } else if (_internetStatus.value == InternetStatus.NO_INTERNET) {
                            _internetStatus.value = InternetStatus.GOOD
                            signalingClient?.sendHealthPing()
                        }
                    } else {
                        _internetStatus.value = InternetStatus.CONNECTING
                        ensureConnected(ctx)
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cm.registerDefaultNetworkCallback(netCallback)
            } else {
                val req = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(req, netCallback)
            }
            networkCallbackRegistered = true
        }
    }

    @Volatile
    private var lastPongAtMillis: Long = 0L

    private val seenSealedIds = java.util.Collections.synchronizedSet(HashSet<String>())

    fun handleIncomingSealedMessage(
        ctx: Context,
        id: String,
        sealedEnvelope: String,
        timestamp: Long,
        fromOfflineMesh: Boolean = false
    ) {
        val crypto = getCrypto(ctx)
        val storage = CallStorage(ctx)
        val unsealed = com.example.webrtccall.security.SealedSenderEnvelope.unseal(
            crypto = crypto,
            sealedPayload = sealedEnvelope,
            fallbackId = id,
            fallbackTs = timestamp
        ) ?: return
        // Deduplicate so a message delivered via Offline P2P Mesh + later via Server/Bridge never duplicates
        if (!seenSealedIds.add(unsealed.id)) return
        if (seenSealedIds.size > 3000) seenSealedIds.clear()

        val normFrom = CallStorage.normalizePhone(unsealed.fromUserId)
        if (storage.isPhoneBlocked(normFrom)) return
        val resolvedName = CallStorage.findSavedContactName(normFrom, storage.getSavedContactsMap())
            ?: unsealed.fromName.ifBlank { normFrom }
        val resolvedPointer = com.example.webrtccall.media.EncryptedChunkedMediaClient.resolveIncomingMediaPointer(
            ctx, unsealed.id, unsealed.kind, unsealed.body
        )
        val storedBody = resolvedPointer ?: when (unsealed.kind) {
            MessageKind.IMAGE, MessageKind.VOICE ->
                EncryptedMediaStore.saveBase64AsEncryptedFile(ctx, unsealed.id, unsealed.body)
            MessageKind.FILE, MessageKind.VIDEO ->
                FileMediaHelper.persistIncomingWirePayload(ctx, unsealed.id, unsealed.body)
            else -> unsealed.body
        }
        val isViewingChat = CallStorage.phonesMatch(activeChatPeerPhone.orEmpty(), normFrom)
        val dm = DirectMessage(
            id = unsealed.id,
            peerPhone = normFrom,
            peerName = resolvedName,
            text = storedBody,
            isFromMe = false,
            kind = unsealed.kind,
            replyToId = unsealed.replyToId,
            replyToPreview = unsealed.replyToPreview,
            expiresAtMillis = unsealed.expiresAt,
            durationSec = unsealed.durationSec,
            timestampMillis = unsealed.timestamp,
            isDelivered = true,
            isRead = isViewingChat
        )
        storage.addDirectMessage(dm)
        if (fromOfflineMesh) {
            OfflineNearbyMeshManager.sendOfflineDeliveryAck(normFrom, unsealed.id)
        }
        if (isViewingChat) {
            storage.markThreadRead(normFrom)
            if (!fromOfflineMesh) {
                signalingClient?.sendMessageRead(normFrom, unsealed.id)
            }
        } else if (storage.isNotificationsEnabled() && !storage.isPhoneMuted(normFrom) && !unsealed.body.startsWith("[SILENT]")) {
            val preview = when (unsealed.kind) {
                MessageKind.VOICE -> "🎤 رسالة صوتية (${unsealed.durationSec} ث)"
                MessageKind.IMAGE -> "🖼️ صورة"
                MessageKind.VIDEO -> "🎬 فيديو"
                MessageKind.FILE -> "📎 ملف"
                MessageKind.LOCATION -> "📍 موقع جغرافي"
                MessageKind.CONTACT -> "👤 جهة اتصال"
                MessageKind.TEXT -> unsealed.body
            }
            CallNotificationManager.showChatMessageNotification(
                context = ctx,
                peerPhone = normFrom,
                peerName = resolvedName,
                messageText = if (fromOfflineMesh) "📡 $preview" else preview
            )
        }
        _messagesVersion.update { it + 1 }
    }

    private fun checkLiveSystemInternet(ctx: Context): Boolean {
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(hasSystemInternet)
    }

    private fun startPingMonitor() {
        pingJob?.cancel()
        lastPongAtMillis = System.currentTimeMillis()
        pingJob = scope.launch {
            while (isActive) {
                val ctx = appContext
                if (ctx != null) {
                    hasSystemInternet = checkLiveSystemInternet(ctx)
                }
                if (!hasSystemInternet) {
                    _isConnected.value = false
                    _serverPingMs.value = null
                    _internetStatus.value = InternetStatus.NO_INTERNET
                } else if (signalingClient?.isConnected() == true) {
                    signalingClient?.sendHealthPing()
                    val sincePong = System.currentTimeMillis() - lastPongAtMillis
                    if (sincePong > 9_000L) {
                        _serverPingMs.value = null
                        _internetStatus.value = InternetStatus.CONNECTING
                        ctx?.let { ensureConnected(it, forceReconnect = true) }
                    } else if (sincePong > 5_000L && _internetStatus.value == InternetStatus.GOOD) {
                        _internetStatus.value = InternetStatus.WEAK
                    }
                } else {
                    _internetStatus.value = InternetStatus.CONNECTING
                    ctx?.let { ensureConnected(it, forceReconnect = false) }
                }
                delay(3_500L)
            }
        }
    }

    fun onAppForegrounded(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        hasSystemInternet = checkLiveSystemInternet(ctx)
        if (!hasSystemInternet) {
            _isConnected.value = false
            _serverPingMs.value = null
            _internetStatus.value = InternetStatus.NO_INTERNET
            return
        }
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendPresenceState(true)
            signalingClient?.sendHealthPing()
            signalingClient?.sendRequestPresenceRefresh()
        } else {
            _internetStatus.value = InternetStatus.CONNECTING
            ensureConnected(ctx, forceReconnect = true)
        }
    }

    fun onAppBackgrounded() {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendPresenceState(false)
        }
    }

    private fun flushPendingOutgoingQueue(ctx: Context) {
        val flushedIds = HashSet<String>()
        val db = com.example.webrtccall.data.WaslLocalDatabase.getInstance(ctx)
        val persistedItems = runCatching { db.loadAllOutbox() }.getOrDefault(emptyList())
        persistedItems.forEach { item ->
            db.removeOutbox(item.id)
            if (!flushedIds.add(item.id)) return@forEach
            sendEncryptedDirectMessage(
                context = ctx,
                id = item.id,
                toUserId = item.peerPhone,
                plainText = item.body,
                timestamp = System.currentTimeMillis(),
                kind = item.kind,
                replyToId = item.replyToId,
                replyToPreview = item.replyToPreview,
                expiresAt = item.expiresAtMillis,
                durationSec = item.durationSec
            )
        }
        val snapshot = synchronized(pendingOutgoingQueue) {
            val copy = pendingOutgoingQueue.toList()
            pendingOutgoingQueue.clear()
            copy
        }
        snapshot.forEach { item ->
            if (!flushedIds.add(item.id)) return@forEach
            sendEncryptedDirectMessage(
                context = ctx,
                id = item.id,
                toUserId = item.toUserId,
                plainText = item.plainText,
                timestamp = item.timestamp,
                kind = item.kind,
                replyToId = item.replyToId,
                replyToPreview = item.replyToPreview,
                expiresAt = item.expiresAt,
                durationSec = item.durationSec
            )
        }
    }

    private val _typingPeers = MutableStateFlow<Set<String>>(emptySet())
    val typingPeers: StateFlow<Set<String>> = _typingPeers.asStateFlow()

    private val _messagesVersion = MutableStateFlow(0L)
    val messagesVersion: StateFlow<Long> = _messagesVersion.asStateFlow()

    private val _rooms = MutableStateFlow<List<ChatRoom>>(emptyList())
    val rooms: StateFlow<List<ChatRoom>> = _rooms.asStateFlow()

    private val _stories = MutableStateFlow<List<StoryItem>>(emptyList())
    val stories: StateFlow<List<StoryItem>> = _stories.asStateFlow()

    private val _pendingDeviceLoginRequest = MutableStateFlow<com.example.webrtccall.model.DeviceLoginRequest?>(null)
    val pendingDeviceLoginRequest: StateFlow<com.example.webrtccall.model.DeviceLoginRequest?> = _pendingDeviceLoginRequest.asStateFlow()

    private val _authSecurityNotice = MutableStateFlow<String?>(null)
    val authSecurityNotice: StateFlow<String?> = _authSecurityNotice.asStateFlow()

    private val _identityKeyChangedPeers = MutableStateFlow<Set<String>>(emptySet())
    val identityKeyChangedPeers: StateFlow<Set<String>> = _identityKeyChangedPeers.asStateFlow()

    @Volatile
    private var pendingRecoveryKeyForNextConnect: String? = null

    fun setPendingRecoveryKey(key: String?) {
        pendingRecoveryKeyForNextConnect = key?.trim()?.takeIf { it.isNotBlank() }
    }

    fun dismissIdentityKeyChanged(peerPhone: String) {
        val norm = CallStorage.normalizePhone(peerPhone)
        _identityKeyChangedPeers.update { it - norm }
    }

    fun clearAuthSecurityNotice() {
        _authSecurityNotice.value = null
    }

    @Volatile
    var onUsernameLookupCallback: ((found: Boolean, user: OnlineUser?, username: String) -> Unit)? = null
    @Volatile
    var onQrTokenResolvedCallback: ((found: Boolean, userId: String?, name: String?, publicKey: String?) -> Unit)? = null

    interface GroupCallEventDelegate {
        fun onGroupCallPeers(roomId: String, peers: List<GroupCallPeer>)
        fun onGroupCallPeerJoined(roomId: String, peer: GroupCallPeer)
        fun onGroupCallPeerLeft(roomId: String, userId: String)
        fun onGroupCallOffer(roomId: String, fromUserId: String, sdp: SessionDescription)
        fun onGroupCallAnswer(roomId: String, fromUserId: String, sdp: SessionDescription)
        fun onGroupCallIce(roomId: String, fromUserId: String, candidate: IceCandidate)
        fun onGroupCallMediaState(roomId: String, userId: String, isMuted: Boolean, isCameraOn: Boolean)
        fun onGroupCallRaiseHand(roomId: String, userId: String, raised: Boolean)
        fun onGroupCallForceMuted(roomId: String)
        fun onGroupCallKicked(roomId: String)
        fun onGroupCallStageMode(roomId: String, enabled: Boolean)
    }

    @Volatile
    private var groupCallDelegate: GroupCallEventDelegate? = null

    fun setGroupCallDelegate(delegate: GroupCallEventDelegate?) {
        groupCallDelegate = delegate
    }

    fun setCallDelegate(delegate: CallEventDelegate?) {
        callDelegate = delegate
    }

    fun isSocketConnected(): Boolean = signalingClient?.isConnected() == true

    @Synchronized
    fun ensureConnected(context: Context, forceReconnect: Boolean = false) {
        val ctx = context.applicationContext
        appContext = ctx
        OfflineNearbyMeshManager.loadAutoWakeSetting(ctx)
        OfflineNearbyMeshManager.setDirectSealedMessageListener { pktId, sealedEnv, ts ->
            handleIncomingSealedMessage(ctx, pktId, sealedEnv, ts, fromOfflineMesh = true)
        }
        OfflineNearbyMeshManager.setDirectAckListener { ackMsgId ->
            CallStorage(ctx).markMessageDelivered(ackMsgId)
            _messagesVersion.update { it + 1 }
        }
        OfflineNearbyMeshManager.setOfflineCallSignalListener { sigJson ->
            handleIncomingOfflineCallSignal(ctx, sigJson)
        }
        OfflineNearbyMeshManager.setNearbyHashesChangedListener { hashes ->
            if (signalingClient?.isConnected() == true) {
                signalingClient?.sendMeshNearbyHashes(hashes)
            }
        }
        OfflineNearbyMeshManager.setRelayAckObservedListener { msgId ->
            if (signalingClient?.isConnected() == true) {
                signalingClient?.sendMeshAckReceived(msgId)
            }
        }
        OfflineNearbyMeshManager.setOfflineDirectChatListener { msgId, senderId, senderName, senderPubKey, kindRaw, body, durationSec, ts ->
            handleIncomingOfflineDirectChat(ctx, msgId, senderId, senderName, senderPubKey, kindRaw, body, durationSec, ts)
        }
        OfflineNearbyMeshManager.setOfflineGroupMessageListener { roomId, msgId, senderId, senderName, encryptedBody, kindRaw, ts ->
            val targetRoom = _rooms.value.firstOrNull { it.id == roomId } ?: return@setOfflineGroupMessageListener
            val gc = getGroupCrypto(ctx)
            val decryptedText = if (encryptedBody.startsWith(GroupCryptoManager.PREFIX)) {
                gc.decryptForRoom(roomId, encryptedBody)
            } else {
                encryptedBody
            }
            val roomMsg = RoomMessage(
                id = msgId,
                roomId = roomId,
                senderPhone = senderId,
                senderName = senderName,
                text = decryptedText,
                kind = MessageKind.fromRaw(kindRaw),
                timestampMillis = ts
            )
            _rooms.update { list ->
                list.map { r ->
                    if (r.id == roomId && r.messages.none { it.id == msgId }) {
                        r.copy(messages = (r.messages + roomMsg).takeLast(120))
                    } else r
                }
            }
            CallStorage(ctx).saveRooms(_rooms.value)
            CallNotificationManager.showChatMessageNotification(
                context = ctx,
                peerPhone = senderId,
                peerName = "${targetRoom.name} • $senderName",
                messageText = "📡 $decryptedText"
            )
        }
        startNetworkHealthWatcher(ctx)
        val storage = CallStorage(ctx)
        if (storage.isLoggedIn() && !checkLiveSystemInternet(ctx)) {
            OfflineNearbyMeshManager.maybeAutoWakeWhenOffline(ctx, storage.getUserName(), storage.getUserId())
        }
        if (_rooms.value.isEmpty()) {
            val cached = storage.loadRooms()
            if (cached.isNotEmpty()) _rooms.value = cached
        }
        if (!storage.isLoggedIn()) return

        if (hasSystemInternet && !isSocketConnected()) {
            _internetStatus.value = InternetStatus.CONNECTING
        }

        val phone = storage.getUserId()
        val name = storage.getUserName().ifBlank { phone }
        val serverUrl = storage.getServerUrl()

        if (!forceReconnect && signalingClient != null && currentPhone == phone && signalingClient?.isConnected() == true) {
            return
        }

        currentPhone = phone
        scope.launch {
            val authToken = fetchAuthTokenIfEnabled(serverUrl, phone, name)
            currentAuthToken = authToken
            connectInternal(ctx, storage, phone, name, serverUrl, authToken)
        }
    }

    @Synchronized
    private fun connectInternal(
        ctx: Context,
        storage: CallStorage,
        phone: String,
        name: String,
        serverUrl: String,
        authToken: String?
    ) {
        val crypto = getCrypto(ctx)
        signalingClient?.disconnect()
        signalingClient = SignalingClient(
            serverUrl = serverUrl,
            listener = object : SignalingClient.Listener {
                override fun onConnectionChanged(connected: Boolean) {
                    _isConnected.value = connected
                    if (connected) {
                        _internetStatus.value = InternetStatus.GOOD
                        signalingClient?.sendHealthPing()
                        startPingMonitor()
                        syncLocalProfileToServer(ctx)
                        signalingClient?.sendRegisterQrToken(storage.getOrCreateOpaqueQrToken())
                        val knownPhones = storage.getAllKnownPeerPhones()
                        if (knownPhones.isNotEmpty()) {
                            val hashes = knownPhones.mapNotNull { CallStorage.hashPhoneCoreSha256(it) }.distinct()
                            signalingClient?.sendSyncContacts(emptyList(), hashes)
                        }
                        val favs = storage.getFavoriteContacts().toList()
                        if (favs.isNotEmpty()) {
                            signalingClient?.sendSyncFavorites(favs)
                        }
                        flushPendingOutgoingQueue(ctx)
                        OfflineNearbyMeshManager.flushInternetBridgePackets(ctx) { pktId, toPhone, sealedEnv, ts ->
                            signalingClient?.sendSealedMessage(pktId, toPhone, sealedEnv, ts)
                        }
                    } else {
                        pingJob?.cancel()
                        _serverPingMs.value = null
                        _internetStatus.value = if (hasSystemInternet) {
                            InternetStatus.CONNECTING
                        } else {
                            InternetStatus.NO_INTERNET
                        }
                    }
                }

                override fun onHealthPongReceived(rttMs: Int) {
                    lastPongAtMillis = System.currentTimeMillis()
                    _serverPingMs.value = rttMs
                    if (_isConnected.value && hasSystemInternet) {
                        _internetStatus.value = if (rttMs > 450) {
                            InternetStatus.WEAK
                        } else {
                            InternetStatus.GOOD
                        }
                    }
                }

                override fun onOnlineUsersUpdated(users: List<OnlineUser>) {
                    val savedNames = storage.getSavedContactsMap()
                    val resolved = users
                        .filterNot { CallStorage.phonesMatch(it.userId, phone) }
                        .map { u ->
                            val norm = CallStorage.normalizePhone(u.userId)
                            if (!u.publicKey.isNullOrBlank()) {
                                val changed = crypto.savePeerPublicKey(norm, u.publicKey)
                                if (changed) {
                                    _identityKeyChangedPeers.update { it + norm }
                                    insertKeyChangedWarning(storage, norm, u.name)
                                }
                            }
                            val savedName = CallStorage.findSavedContactName(norm, savedNames)
                            u.copy(name = savedName ?: u.name)
                        }
                        .distinctBy { CallStorage.phoneCoreKey(it.userId).ifBlank { it.userId } }
                        .sortedWith(
                            compareByDescending<OnlineUser> { it.isOnline }
                                .thenByDescending { it.lastSeenMillis }
                        )
                    _onlineUsers.value = resolved
                }

                override fun onPresenceUpdated(user: OnlineUser) {
                    if (CallStorage.phonesMatch(user.userId, phone)) return
                    val norm = CallStorage.normalizePhone(user.userId)
                    if (!user.publicKey.isNullOrBlank()) {
                        val changed = crypto.savePeerPublicKey(norm, user.publicKey)
                        if (changed) {
                            _identityKeyChangedPeers.update { it + norm }
                            insertKeyChangedWarning(storage, norm, user.name)
                        }
                    }
                    val savedNames = storage.getSavedContactsMap()
                    val savedName = CallStorage.findSavedContactName(norm, savedNames)
                    val updatedUser = user.copy(name = savedName ?: user.name)
                    _onlineUsers.update { current ->
                        val without = current.filterNot { CallStorage.phonesMatch(it.userId, norm) }
                        (without + updatedUser).sortedWith(
                            compareByDescending<OnlineUser> { it.isOnline }
                                .thenByDescending { it.lastSeenMillis }
                        )
                    }
                    // Auto-retry queued offline E2EE messages the instant this peer comes online!
                    if (user.isOnline) {
                        flushPendingOutgoingQueue(ctx)
                        OfflineNearbyMeshManager.flushInternetBridgePackets(ctx) { pktId, toPhone, sealedEnv, ts ->
                            signalingClient?.sendSealedMessage(pktId, toPhone, sealedEnv, ts)
                        }
                    }
                }

                override fun onContactJoined(user: OnlineUser) {
                    if (CallStorage.phonesMatch(user.userId, phone)) return
                    val savedName = CallStorage.findSavedContactName(user.userId, storage.getSavedContactsMap()) ?: user.name
                    if (storage.isNotificationsEnabled()) {
                        CallNotificationManager.showChatMessageNotification(
                            context = ctx,
                            peerPhone = user.userId,
                            peerName = savedName,
                            messageText = "🎉 انضم $savedName إلى وَصل الآن — اضغط للترحيب به!"
                        )
                    }
                }

                override fun onUsernameLookupResult(found: Boolean, user: OnlineUser?, username: String) {
                    if (found && user != null) {
                        val norm = CallStorage.normalizePhone(user.userId)
                        if (!user.publicKey.isNullOrBlank()) {
                            crypto.savePeerPublicKey(norm, user.publicKey)
                        }
                        storage.addSavedContact(norm, user.name.ifBlank { "@$username" })
                        _onlineUsers.update { cur ->
                            (cur.filterNot { CallStorage.phonesMatch(it.userId, norm) } + user)
                        }
                    }
                    onUsernameLookupCallback?.invoke(found, user, username)
                }

                override fun onIncomingCall(info: IncomingCallInfo) {
                    if (storage.isPhoneBlocked(info.callerId)) return
                    // Confirm to caller that this device actually received the call and is now ringing
                    signalingClient?.sendCallRinging(info.callId, info.callerId, currentPhone)
                    CallNotificationManager.showIncomingCallNotification(
                        context = ctx,
                        callId = info.callId,
                        callerId = info.callerId,
                        callerName = info.callerName,
                        callType = info.callType
                    )
                    callDelegate?.onIncomingCall(info)
                }

                override fun onCallRinging(callId: String, calleeId: String) {
                    callDelegate?.onCallRinging(callId, calleeId)
                }

                override fun onCallAccepted(callId: String, calleeId: String) {
                    callDelegate?.onCallAccepted(callId, calleeId)
                }

                override fun onCallRejected(callId: String, reason: String) {
                    callDelegate?.onCallRejected(callId, reason)
                }

                override fun onCallBusy(callId: String) {
                    callDelegate?.onCallBusy(callId)
                }

                override fun onCallUnavailable(callId: String, reason: String) {
                    callDelegate?.onCallUnavailable(callId, reason)
                }

                override fun onCallEnded(callId: String) {
                    CallNotificationManager.cancelIncomingNotification(ctx)
                    callDelegate?.onCallEnded(callId)
                }

                override fun onOfferReceived(fromUserId: String, sdp: SessionDescription) {
                    callDelegate?.onOfferReceived(fromUserId, sdp)
                }

                override fun onAnswerReceived(fromUserId: String, sdp: SessionDescription) {
                    callDelegate?.onAnswerReceived(fromUserId, sdp)
                }

                override fun onIceCandidateReceived(fromUserId: String, candidate: IceCandidate) {
                    callDelegate?.onIceCandidateReceived(fromUserId, candidate)
                }

                override fun onRemoteMediaStateChanged(isMuted: Boolean, isCameraOn: Boolean) {
                    callDelegate?.onRemoteMediaStateChanged(isMuted, isCameraOn)
                }

                override fun onUpgradeToVideoReceived(fromUserId: String, callId: String) {
                    callDelegate?.onUpgradeToVideoReceived(fromUserId, callId)
                }

                override fun onDirectMessageReceived(
                    id: String,
                    fromUserId: String,
                    fromName: String,
                    senderPublicKey: String?,
                    kind: String,
                    text: String,
                    replyToId: String?,
                    replyToPreview: String?,
                    expiresAt: Long?,
                    durationSec: Int,
                    timestamp: Long
                ) {
                    val normFrom = CallStorage.normalizePhone(fromUserId)
                    if (storage.isPhoneBlocked(normFrom)) return

                    val msgKind = MessageKind.fromRaw(kind)
                    val decryptedText = crypto.decryptFromPeer(normFrom, text, senderPublicKey)
                    val decryptedReply = replyToPreview?.let { crypto.decryptFromPeer(normFrom, it, senderPublicKey) }
                    val resolvedPointer = com.example.webrtccall.media.EncryptedChunkedMediaClient.resolveIncomingMediaPointer(
                        ctx, id, msgKind, decryptedText
                    )
                    val storedBody = resolvedPointer ?: when (msgKind) {
                        MessageKind.IMAGE, MessageKind.VOICE ->
                            EncryptedMediaStore.saveBase64AsEncryptedFile(ctx, id, decryptedText)
                        MessageKind.FILE, MessageKind.VIDEO ->
                            FileMediaHelper.persistIncomingWirePayload(ctx, id, decryptedText)
                        MessageKind.TEXT, MessageKind.LOCATION, MessageKind.CONTACT -> decryptedText
                    }
                    val isViewingChat = activeChatPeerPhone != null &&
                        CallStorage.normalizePhone(activeChatPeerPhone!!) == normFrom

                    val msg = DirectMessage(
                        id = id,
                        peerPhone = normFrom,
                        peerName = fromName.ifBlank { normFrom },
                        text = storedBody,
                        isFromMe = false,
                        kind = msgKind,
                        replyToId = replyToId,
                        replyToPreview = decryptedReply,
                        expiresAtMillis = expiresAt,
                        durationSec = durationSec,
                        timestampMillis = timestamp,
                        isDelivered = true,
                        isRead = isViewingChat
                    )
                    storage.addDirectMessage(msg)

                    if (isViewingChat) {
                        storage.markThreadRead(normFrom)
                        signalingClient?.sendMessageRead(normFrom, id)
                    } else if (storage.isNotificationsEnabled() && !storage.isPhoneMuted(normFrom) && !decryptedText.startsWith("[SILENT]")) {
                        val notifBody = when (msgKind) {
                            MessageKind.VOICE -> "🎤 رسالة صوتية (${durationSec} ث)"
                            MessageKind.IMAGE -> "🖼️ صورة مشفّرة"
                            MessageKind.VIDEO -> "🎬 فيديو مشفّر"
                            MessageKind.LOCATION -> "📍 موقع جغرافي"
                            MessageKind.CONTACT -> "👤 بطاقة جهة اتصال"
                            MessageKind.FILE -> {
                                val doc = FileMediaHelper.parseLocalRef(storedBody)
                                "📎 ملف: ${doc?.name ?: "مستند مشفّر"}"
                            }
                            MessageKind.TEXT -> decryptedText
                        }
                        CallNotificationManager.showChatMessageNotification(
                            context = ctx,
                            peerPhone = normFrom,
                            peerName = msg.peerName,
                            messageText = notifBody
                        )
                    }
                    _messagesVersion.update { it + 1 }
                }

                override fun onMessageEdited(fromUserId: String, messageId: String, newText: String) {
                    val normFrom = CallStorage.normalizePhone(fromUserId)
                    val decrypted = crypto.decryptFromPeer(normFrom, newText)
                    storage.editDirectMessage(messageId, decrypted)
                    _messagesVersion.update { it + 1 }
                }

                override fun onMessageDeleted(fromUserId: String, messageId: String) {
                    storage.deleteDirectMessage(messageId)
                    _messagesVersion.update { it + 1 }
                }

                override fun onMessageReacted(fromUserId: String, messageId: String, emoji: String) {
                    storage.reactDirectMessage(messageId, emoji)
                    _messagesVersion.update { it + 1 }
                }

                override fun onRoomsListUpdated(rooms: List<ChatRoom>) {
                    val gc = getGroupCrypto(ctx)
                    val decryptedServerRooms = rooms.map { r ->
                        r.copy(messages = r.messages.map { m ->
                            if (m.text.startsWith(GroupCryptoManager.PREFIX)) m.copy(text = gc.decryptForRoom(r.id, m.text))
                            else m
                        })
                    }
                    val localRooms = _rooms.value.ifEmpty { storage.loadRooms() }
                    val leftIds = storage.getExplicitlyLeftRoomIds()
                    val serverIds = decryptedServerRooms.map { it.id }.toSet()
                    val missingOnServer = localRooms.filter { it.id !in serverIds && it.id !in leftIds }
                    val merged = CallStorage.mergeRooms(localRooms, decryptedServerRooms, leftIds)
                    _rooms.value = merged
                    storage.saveRooms(merged)
                    if (missingOnServer.isNotEmpty()) {
                        signalingClient?.sendSyncRooms(missingOnServer)
                    }
                }

                override fun onRoomMessageReceived(message: RoomMessage) {
                    val gc = getGroupCrypto(ctx)
                    val decryptedMsg = if (message.text.startsWith(GroupCryptoManager.PREFIX)) {
                        message.copy(text = gc.decryptForRoom(message.roomId, message.text))
                    } else message
                    _rooms.update { list ->
                        list.map { room ->
                            if (room.id == decryptedMsg.roomId && room.messages.none { it.id == decryptedMsg.id }) {
                                room.copy(messages = (room.messages + decryptedMsg).takeLast(120))
                            } else room
                        }
                    }
                    storage.saveRooms(_rooms.value)
                }

                override fun onRoomKeyReceived(roomId: String, fromUserId: String, senderPublicKey: String?, encryptedKey: String) {
                    val normFrom = CallStorage.normalizePhone(fromUserId)
                    val decryptedKey = crypto.decryptFromPeer(normFrom, encryptedKey, senderPublicKey)
                    if (decryptedKey.isNotBlank() && !decryptedKey.startsWith("🔒")) {
                        val gc = getGroupCrypto(ctx)
                        gc.saveRoomKey(roomId, decryptedKey)
                        _rooms.update { list ->
                            list.map { r ->
                                if (r.id == roomId) {
                                    r.copy(messages = r.messages.map { m ->
                                        if (m.text.startsWith(GroupCryptoManager.PREFIX)) m.copy(text = gc.decryptForRoom(roomId, m.text))
                                        else m
                                    })
                                } else r
                            }
                        }
                        storage.saveRooms(_rooms.value)
                    }
                }

                override fun onRoomPollUpdated(roomId: String, messageId: String, options: List<PollOptionItem>) {
                    _rooms.update { list ->
                        list.map { room ->
                            if (room.id == roomId) {
                                room.copy(
                                    messages = room.messages.map { m ->
                                        if (m.id == messageId) m.copy(pollOptions = options) else m
                                    }
                                )
                            } else room
                        }
                    }
                }

                override fun onGroupCallPeers(roomId: String, peers: List<GroupCallPeer>) {
                    groupCallDelegate?.onGroupCallPeers(roomId, peers)
                }

                override fun onGroupCallPeerJoined(roomId: String, peer: GroupCallPeer) {
                    groupCallDelegate?.onGroupCallPeerJoined(roomId, peer)
                }

                override fun onGroupCallPeerLeft(roomId: String, userId: String) {
                    groupCallDelegate?.onGroupCallPeerLeft(roomId, userId)
                }

                override fun onGroupCallOffer(roomId: String, fromUserId: String, sdp: SessionDescription) {
                    groupCallDelegate?.onGroupCallOffer(roomId, fromUserId, sdp)
                }

                override fun onGroupCallAnswer(roomId: String, fromUserId: String, sdp: SessionDescription) {
                    groupCallDelegate?.onGroupCallAnswer(roomId, fromUserId, sdp)
                }

                override fun onGroupCallIce(roomId: String, fromUserId: String, candidate: IceCandidate) {
                    groupCallDelegate?.onGroupCallIce(roomId, fromUserId, candidate)
                }

                override fun onGroupCallMediaState(roomId: String, userId: String, isMuted: Boolean, isCameraOn: Boolean) {
                    groupCallDelegate?.onGroupCallMediaState(roomId, userId, isMuted, isCameraOn)
                }

                override fun onGroupCallRaiseHand(roomId: String, userId: String, raised: Boolean) {
                    groupCallDelegate?.onGroupCallRaiseHand(roomId, userId, raised)
                }

                override fun onGroupCallForceMuted(roomId: String) {
                    groupCallDelegate?.onGroupCallForceMuted(roomId)
                }

                override fun onGroupCallKicked(roomId: String) {
                    groupCallDelegate?.onGroupCallKicked(roomId)
                }

                override fun onGroupCallStageMode(roomId: String, enabled: Boolean) {
                    groupCallDelegate?.onGroupCallStageMode(roomId, enabled)
                }

                override fun onStoriesListUpdated(stories: List<StoryItem>) {
                    _stories.value = stories
                }

                override fun onStoryAdded(story: StoryItem) {
                    _stories.update { cur -> (listOf(story) + cur.filterNot { it.id == story.id }).take(40) }
                }

                override fun onMessageDelivered(id: String, toUserId: String) {
                    storage.markMessageDelivered(id)
                    _messagesVersion.update { it + 1 }
                }

                override fun onPeerTyping(fromUserId: String, isTyping: Boolean) {
                    val norm = CallStorage.normalizePhone(fromUserId)
                    _typingPeers.update { current ->
                        if (isTyping) current + norm else current - norm
                    }
                }

                override fun onPeerMessageRead(fromUserId: String) {
                    storage.markOutgoingReadByPeer(fromUserId)
                    _messagesVersion.update { it + 1 }
                }
                override fun onAuthError(reason: String) {
                    _authSecurityNotice.value = "🛡️ $reason"
                }

                override fun onAuthPendingApproval(requestId: String, message: String) {
                    _authSecurityNotice.value = "⏳ $message"
                }

                override fun onDeviceLoginRequest(request: com.example.webrtccall.model.DeviceLoginRequest) {
                    _pendingDeviceLoginRequest.value = request
                }

                override fun onSessionTransferred(reason: String) {
                    _authSecurityNotice.value = "🔐 $reason"
                }

                override fun onActiveSessionsUpdated(sessions: List<com.example.webrtccall.model.ActiveSessionItem>) {
                    _activeSessions.value = sessions
                }

                override fun onQrTokenResolved(found: Boolean, userId: String?, name: String?, publicKey: String?) {
                    if (found && !userId.isNullOrBlank() && !publicKey.isNullOrBlank()) {
                        crypto.savePeerPublicKey(CallStorage.normalizePhone(userId), publicKey)
                    }
                    onQrTokenResolvedCallback?.invoke(found, userId, name, publicKey)
                }

                override fun onSealedMessageReceived(id: String, sealedEnvelope: String, timestamp: Long) {
                    handleIncomingSealedMessage(ctx, id, sealedEnvelope, timestamp, fromOfflineMesh = false)
                }

                override fun onMeshDownlinkEnvelope(
                    id: String,
                    recipientHash: String,
                    toUserId: String,
                    sealedEnvelope: String,
                    timestamp: Long
                ) {
                    OfflineNearbyMeshManager.injectDownlinkFromServer(
                        packetId = id,
                        recipientHash = recipientHash,
                        targetPhone = toUserId,
                        sealedEnvelope = sealedEnvelope,
                        timestampMillis = timestamp
                    )
                }

                override fun onProximityGraphReceived(
                    authorized: Boolean,
                    reason: String,
                    links: List<WaslMeshProtocol.ProximityLinkItem>
                ) {
                    if (authorized) {
                        _proximityGraphError.value = null
                        _serverProximityLinks.value = links
                    } else {
                        _proximityGraphError.value = reason.ifBlank { "غير مصرّح بالوصول لخريطة القرب" }
                    }
                }
            }
        )
        val recKey = pendingRecoveryKeyForNextConnect
        pendingRecoveryKeyForNextConnect = null
        signalingClient?.connect(
            userId = phone,
            userName = name,
            fcmToken = storage.getFcmToken(),
            authToken = authToken,
            publicKey = crypto.getDevicePublicKeyBase64(),
            recoveryKey = recKey,
            recoveryKeyHash = crypto.getRecoveryKeyHash(),
            signChallenge = { nonce -> crypto.signAuthChallenge(nonce) }
        )
    }

    private fun handleIncomingOfflineDirectChat(
        ctx: Context,
        msgId: String,
        senderId: String,
        senderName: String,
        senderPubKey: String?,
        kindRaw: String,
        body: String,
        durationSec: Int,
        timestamp: Long
    ) {
        if (!seenSealedIds.add(msgId)) return
        if (seenSealedIds.size > 3000) seenSealedIds.clear()
        val storage = CallStorage(ctx)
        val normFrom = if (senderId.startsWith("bt_") || senderId.startsWith("offline_")) senderId
        else CallStorage.normalizePhone(senderId).ifBlank { senderId }
        if (storage.isPhoneBlocked(normFrom)) return
        // Auto Public Key Handshake: cache sender's ECDH P-256 public key immediately for full E2EE!
        if (!senderPubKey.isNullOrBlank() && !normFrom.startsWith("bt_") && !normFrom.startsWith("offline_")) {
            getCrypto(ctx).savePeerPublicKey(normFrom, senderPubKey)
            // Seamless Online <-> Offline Thread Merge: merge any temporary bt_/offline_ thread with same name
            storage.buildChatThreads(emptySet(), emptyMap(), emptyMap(), emptySet())
                .filter { (it.peerPhone.startsWith("bt_") || it.peerPhone.startsWith("offline_")) && it.peerName.equals(senderName, ignoreCase = true) }
                .forEach { oldThread ->
                    storage.mergeLocalOfflineThreadIntoPhone(oldThread.peerPhone, normFrom, senderName)
                }
        }
        val resolvedName = CallStorage.findSavedContactName(normFrom, storage.getSavedContactsMap())
            ?: senderName.ifBlank { normFrom }
        val kind = MessageKind.fromRaw(kindRaw)
        val storedBody = when (kind) {
            MessageKind.IMAGE, MessageKind.VOICE ->
                EncryptedMediaStore.saveBase64AsEncryptedFile(ctx, msgId, body)
            MessageKind.FILE, MessageKind.VIDEO ->
                FileMediaHelper.persistIncomingWirePayload(ctx, msgId, body)
            else -> body
        }
        val isViewingChat = CallStorage.phonesMatch(activeChatPeerPhone.orEmpty(), normFrom) ||
            activeChatPeerPhone == normFrom
        val dm = DirectMessage(
            id = msgId,
            peerPhone = normFrom,
            peerName = resolvedName,
            text = storedBody,
            isFromMe = false,
            kind = kind,
            durationSec = durationSec,
            timestampMillis = timestamp,
            isDelivered = true,
            isRead = isViewingChat
        )
        storage.addDirectMessage(dm)
        OfflineNearbyMeshManager.sendOfflineDeliveryAck(normFrom, msgId)
        if (isViewingChat) {
            storage.markThreadRead(normFrom)
        } else if (storage.isNotificationsEnabled() && !storage.isPhoneMuted(normFrom)) {
            val preview = when (kind) {
                MessageKind.VOICE -> "🎤 رسالة صوتية (${durationSec} ث)"
                MessageKind.IMAGE -> "🖼️ صورة"
                MessageKind.VIDEO -> "🎬 فيديو"
                MessageKind.FILE -> "📎 ملف"
                MessageKind.LOCATION -> "📍 موقع جغرافي"
                MessageKind.CONTACT -> "👤 جهة اتصال"
                MessageKind.TEXT -> body
            }
            CallNotificationManager.showChatMessageNotification(
                context = ctx,
                peerPhone = normFrom,
                peerName = resolvedName,
                messageText = "📡 $preview"
            )
        }
        _messagesVersion.update { it + 1 }
    }

    fun fetchAndCachePeerPublicKey(context: Context, peerPhone: String, onReady: (String?) -> Unit = {}) {
        val ctx = context.applicationContext
        val norm = CallStorage.normalizePhone(peerPhone)
        val crypto = getCrypto(ctx)
        val cached = crypto.getPeerPublicKey(norm)
        if (!cached.isNullOrBlank()) {
            onReady(cached)
            return
        }
        if (!inFlightKeyLookups.add(norm)) return
        scope.launch {
            try {
                val fetched = runCatching {
                    val base = CallStorage(ctx).getServerUrl().trimEnd('/')
                    val encoded = URLEncoder.encode(norm, "UTF-8")
                    val conn = (URL("$base/api/keys/$encoded").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 5000
                        currentAuthToken?.let { setRequestProperty("Authorization", "Bearer $it") }
                    }
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    JSONObject(text).optString("publicKey").takeIf { it.isNotBlank() && it != "null" }
                }.getOrNull()
                if (!fetched.isNullOrBlank()) {
                    crypto.savePeerPublicKey(norm, fetched)
                }
                onReady(fetched)
            } finally {
                inFlightKeyLookups.remove(norm)
            }
        }
    }

    /**
     * Strict E2EE transmission: NEVER downgrades silently to plaintext if peer's public key is missing.
     */
    fun sendEncryptedDirectMessage(
        context: Context,
        id: String,
        toUserId: String,
        plainText: String,
        timestamp: Long,
        kind: MessageKind = MessageKind.TEXT,
        replyToId: String? = null,
        replyToPreview: String? = null,
        expiresAt: Long? = null,
        durationSec: Int = 0
    ) {
        // Direct Offline Radar peer chat (bt_... / offline_...): ALWAYS route directly over local Mesh
        // (Wi-Fi / Wi-Fi Direct / Classic Bluetooth RFCOMM / BLE) even if THIS phone has internet!
        if (toUserId.startsWith("bt_") || toUserId.startsWith("offline_")) {
            val myStorage = CallStorage(context)
            val myId = currentPhone.ifBlank { myStorage.getUserId() }
            val myName = myStorage.getUserName().ifBlank { myId }
            if (!OfflineNearbyMeshManager.isActive.value) {
                OfflineNearbyMeshManager.start(context, myName, myId)
            }
            OfflineNearbyMeshManager.sendOfflineDirectChatMessage(
                msgId = id,
                targetPeerId = toUserId,
                senderId = myId,
                senderName = myName,
                kindRaw = kind.raw,
                body = plainText,
                durationSec = durationSec,
                timestampMillis = timestamp
            )
            return
        }
        val normTo = CallStorage.normalizePhone(toUserId)
        if (signalingClient?.isConnected() != true) {
            runCatching {
                com.example.webrtccall.data.WaslLocalDatabase.getInstance(context).enqueueOutbox(
                    com.example.webrtccall.data.WaslLocalDatabase.PersistedOutboxItem(
                        id = id,
                        peerPhone = normTo,
                        body = plainText,
                        kind = kind,
                        replyToId = replyToId,
                        replyToPreview = replyToPreview,
                        durationSec = durationSec,
                        expiresAtMillis = expiresAt
                    )
                )
            }
            pendingOutgoingQueue.add(
                PendingOutgoingMessage(id, normTo, plainText, timestamp, kind, replyToId, replyToPreview, expiresAt, durationSec)
            )
            PendingOutboxJobService.schedule(context)
            // Unified Seamless Offline Delivery across the ENTIRE app:
            // Automatically wakes Offline Mesh if not already active, then sends via Sealed Sender
            // (Direct P2P + Internet Bridge) OR OFFLINE_DM (strangers / Galaxy J6 / first-time offline)!
            if (kind in setOf(MessageKind.TEXT, MessageKind.VOICE, MessageKind.IMAGE, MessageKind.LOCATION, MessageKind.CONTACT)) {
                val crypto = getCrypto(context)
                val myStorage = CallStorage(context)
                val myId = currentPhone.ifBlank { myStorage.getUserId() }
                val myName = myStorage.getUserName().ifBlank { myId }
                if (!OfflineNearbyMeshManager.isActive.value) {
                    OfflineNearbyMeshManager.start(context, myName, myId)
                }
                val isLocalOnlyId = toUserId.startsWith("bt_") || toUserId.startsWith("offline_")
                val targetKey = if (isLocalOnlyId) toUserId else normTo
                val peerPub = if (isLocalOnlyId) null else crypto.getPeerPublicKey(normTo)
                var sentSealed = false
                if (!peerPub.isNullOrBlank()) {
                    val sealed = com.example.webrtccall.security.SealedSenderEnvelope.seal(
                        crypto = crypto,
                        peerPublicKeyBase64 = peerPub,
                        id = id,
                        fromUserId = myId,
                        fromName = myName,
                        kind = kind,
                        body = plainText,
                        replyToId = replyToId,
                        replyToPreview = replyToPreview,
                        durationSec = durationSec,
                        expiresAt = expiresAt,
                        timestamp = timestamp
                    )
                    if (sealed != null && sealed.length <= 512_000) {
                        OfflineNearbyMeshManager.queueInternetBridgePacket(normTo, sealed, packetIdOverride = id)
                        sentSealed = true
                    }
                }
                if (!sentSealed && plainText.length <= 450_000) {
                    OfflineNearbyMeshManager.sendOfflineDirectChatMessage(
                        msgId = id,
                        targetPeerId = targetKey,
                        senderId = myId,
                        senderName = myName,
                        kindRaw = kind.raw,
                        body = plainText,
                        durationSec = durationSec,
                        timestampMillis = timestamp
                    )
                }
            }
            return
        }
        val crypto = getCrypto(context)
        val myName = CallStorage(context).getUserName().ifBlank { currentPhone }
        val peerPub = crypto.getPeerPublicKey(normTo)
        if (!peerPub.isNullOrBlank()) {
            val sealed = com.example.webrtccall.security.SealedSenderEnvelope.seal(
                crypto = crypto,
                peerPublicKeyBase64 = peerPub,
                id = id,
                fromUserId = currentPhone,
                fromName = myName,
                kind = kind,
                body = plainText,
                replyToId = replyToId,
                replyToPreview = replyToPreview,
                durationSec = durationSec,
                expiresAt = expiresAt,
                timestamp = timestamp
            )
            if (sealed != null) {
                signalingClient?.sendSealedMessage(id, normTo, sealed, timestamp)
                return
            }
        }
        val encrypted = crypto.encryptForPeer(normTo, plainText)
        val encryptedReply = replyToPreview?.let { crypto.encryptForPeer(normTo, it) }
        if (encrypted != null) {
            signalingClient?.sendDirectMessage(
                id, normTo, encrypted, timestamp, kind.raw, replyToId, encryptedReply, expiresAt, durationSec
            )
        } else {
            fetchAndCachePeerPublicKey(context, normTo) { pubKey ->
                if (pubKey.isNullOrBlank()) {
                    Log.w(TAG, "Refused unencrypted send to $normTo: missing peer public key (Zero-Downgrade E2EE)")
                    return@fetchAndCachePeerPublicKey
                }
                val sealed = com.example.webrtccall.security.SealedSenderEnvelope.seal(
                    crypto = crypto,
                    peerPublicKeyBase64 = pubKey,
                    id = id,
                    fromUserId = currentPhone,
                    fromName = myName,
                    kind = kind,
                    body = plainText,
                    replyToId = replyToId,
                    replyToPreview = replyToPreview,
                    durationSec = durationSec,
                    expiresAt = expiresAt,
                    timestamp = timestamp
                )
                if (sealed != null) {
                    signalingClient?.sendSealedMessage(id, normTo, sealed, timestamp)
                    return@fetchAndCachePeerPublicKey
                }
                val payload = crypto.encryptWithPublicKey(pubKey, plainText) ?: return@fetchAndCachePeerPublicKey
                val encReply = replyToPreview?.let { crypto.encryptWithPublicKey(pubKey, it) }
                signalingClient?.sendDirectMessage(
                    id, normTo, payload, timestamp, kind.raw, replyToId, encReply, expiresAt, durationSec
                )
            }
        }
    }

    fun sendEncryptedEditMessage(context: Context, toUserId: String, messageId: String, newPlainText: String) {
        val normTo = CallStorage.normalizePhone(toUserId)
        val encrypted = getCrypto(context).encryptForPeer(normTo, newPlainText) ?: return
        signalingClient?.sendEditMessage(normTo, messageId, encrypted)
    }

    fun sendDeleteMessage(toUserId: String, messageId: String) {
        signalingClient?.sendDeleteMessage(CallStorage.normalizePhone(toUserId), messageId)
    }

    fun sendReactMessage(toUserId: String, messageId: String, emoji: String) {
        signalingClient?.sendReactMessage(CallStorage.normalizePhone(toUserId), messageId, emoji)
    }

    fun syncLocalProfileToServer(context: Context) {
        val ctx = context.applicationContext
        val storage = CallStorage(ctx)
        if (!storage.isLoggedIn()) return
        val photos = storage.loadProfilePhotos()
        val activeId = storage.getActiveProfilePhotoId()
        val activeRef = photos.firstOrNull { it.id == activeId }?.storedRef ?: photos.firstOrNull()?.storedRef
        val activeBase64 = activeRef?.let { ref ->
            EncryptedMediaStore.readDecryptedBytes(ctx, ref)?.let { bytes ->
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
        signalingClient?.sendUpdateProfile(
            name = storage.getUserName(),
            username = storage.getUsername(),
            bio = storage.getBio(),
            activePhotoBase64 = activeBase64,
            photoVisibility = storage.getPhotoVisibility().raw,
            lastSeenVisibility = storage.getLastSeenVisibility().raw,
            callVisibility = storage.getCallVisibility().raw
        )
    }

    fun sendSyncContacts(phones: List<String>) {
        // Privacy-first Zero-Knowledge Discovery: send SHA-256 hashes of phoneCoreKeys instead of raw numbers!
        val hashes = phones.mapNotNull { CallStorage.hashPhoneCoreSha256(it) }.distinct()
        if (hashes.isNotEmpty()) {
            signalingClient?.sendSyncContacts(emptyList(), hashes)
        }
    }

    fun sendLookupUsername(username: String) {
        signalingClient?.sendLookupUsername(username)
    }

    private fun insertKeyChangedWarning(storage: CallStorage, peerPhone: String, peerName: String) {
        storage.addDirectMessage(
            DirectMessage(
                id = "key_chg_${peerPhone}_${System.currentTimeMillis()}",
                peerPhone = peerPhone,
                peerName = peerName,
                text = "⚠️ تغيّر مفتاح التشفير لجهاز $peerName — يُنصح بالتحقق من Safety Number في إعدادات الأمان.",
                isFromMe = false,
                kind = MessageKind.TEXT,
                timestampMillis = System.currentTimeMillis(),
                isDelivered = true,
                isRead = false
            )
        )
        _messagesVersion.update { it + 1 }
    }

    fun sendBlockUser(targetUserId: String) {
        signalingClient?.sendBlockUser(CallStorage.normalizePhone(targetUserId))
    }

    fun sendUnblockUser(targetUserId: String) {
        signalingClient?.sendUnblockUser(CallStorage.normalizePhone(targetUserId))
    }

    fun sendCreateRoom(name: String, isChannel: Boolean, members: List<String>) {
        signalingClient?.sendCreateRoom(name, isChannel, members)
    }

    fun sendAddRoomMember(roomId: String, memberPhone: String) {
        signalingClient?.sendAddRoomMember(roomId, CallStorage.normalizePhone(memberPhone))
    }

    fun sendRemoveRoomMember(roomId: String, memberPhone: String) {
        val normRemoved = CallStorage.normalizePhone(memberPhone)
        signalingClient?.sendRemoveRoomMember(roomId, normRemoved)
        // Auto Group Key Rotation (Post-Compromise Secrecy): rotate AES-256 key and redistribute to remaining members
        val ctx = appContext ?: return
        val room = _rooms.value.firstOrNull { it.id == roomId } ?: return
        val newRoomKey = getGroupCrypto(ctx).rotateRoomKey(roomId)
        val crypto = getCrypto(ctx)
        val remaining = room.members
            .map { CallStorage.normalizePhone(it) }
            .filter { it.isNotBlank() && !CallStorage.phonesMatch(it, normRemoved) && !CallStorage.phonesMatch(it, currentPhone) }
            .distinct()
        remaining.forEach { peer ->
            val encKey = crypto.encryptForPeer(peer, newRoomKey)
            if (encKey != null) {
                signalingClient?.sendShareRoomKey(roomId, peer, encKey)
            } else {
                fetchAndCachePeerPublicKey(ctx, peer) { pubKey ->
                    if (!pubKey.isNullOrBlank()) {
                        val enc = crypto.encryptWithPublicKey(pubKey, newRoomKey)
                        if (enc != null) signalingClient?.sendShareRoomKey(roomId, peer, enc)
                    }
                }
            }
        }
    }

    fun sendToggleRoomAdmin(roomId: String, memberPhone: String) {
        signalingClient?.sendToggleRoomAdmin(roomId, memberPhone)
    }

    fun sendUpdateRoomInfo(roomId: String, name: String, description: String) {
        signalingClient?.sendUpdateRoomInfo(roomId, name, description)
    }

    fun sendUpdateRoomSettings(roomId: String, slowModeSeconds: Int, protectContent: Boolean) {
        signalingClient?.sendUpdateRoomSettings(roomId, slowModeSeconds, protectContent)
    }

    fun sendAddRoomTopic(roomId: String, topicName: String) {
        signalingClient?.sendAddRoomTopic(roomId, topicName)
    }

    fun sendJoinRoomByCode(inviteCode: String) {
        signalingClient?.sendJoinRoomByCode(inviteCode)
    }

    fun sendPublishStory(
        id: String,
        caption: String,
        imageBase64: String?,
        bgColorIndex: Int = 0,
        privacy: String = "contacts",
        durationHours: Int = 24
    ) {
        signalingClient?.sendPublishStory(id, caption, imageBase64, bgColorIndex, privacy, durationHours)
    }

    fun sendViewStory(storyId: String, ownerId: String) {
        signalingClient?.sendViewStory(storyId, ownerId)
    }

    fun sendDeleteStory(storyId: String) {
        signalingClient?.sendDeleteStory(storyId)
    }

    fun sendRespondDeviceApproval(requestId: String, approved: Boolean) {
        _pendingDeviceLoginRequest.value = null
        signalingClient?.sendRespondDeviceApproval(requestId, approved)
    }

    fun sendUpdateRecoveryHash(hash: String) {
        signalingClient?.sendUpdateRecoveryHash(hash)
    }

    fun sendSyncFavorites(phones: List<String>) {
        signalingClient?.sendSyncFavorites(phones)
    }

    fun sendRoomMessage(
        roomId: String,
        id: String,
        text: String = "",
        kind: String = "text",
        mediaData: String? = null,
        fileName: String? = null,
        topicName: String = "عام",
        pollQuestion: String? = null,
        pollOptions: List<String>? = null,
        quizCorrectIndex: Int = -1
    ) {
        val ctx = appContext
        val room = _rooms.value.firstOrNull { it.id == roomId }
        val wireText = if (ctx != null && text.isNotBlank() && kind == "text" && room != null && !room.isChannel) {
            val gc = getGroupCrypto(ctx)
            val roomKey = gc.getOrCreateRoomKey(roomId)
            val crypto = getCrypto(ctx)
            room.members.forEach { member ->
                if (!CallStorage.phonesMatch(member, currentPhone)) {
                    crypto.encryptForPeer(CallStorage.normalizePhone(member), roomKey)?.let { encKey ->
                        signalingClient?.sendShareRoomKey(roomId, member, encKey)
                    }
                }
            }
            gc.encryptForRoom(roomId, text)
        } else {
            text
        }
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendRoomMessage(roomId, id, wireText, kind, mediaData, fileName, topicName, pollQuestion, pollOptions, quizCorrectIndex)
        } else if (ctx != null && wireText.isNotBlank()) {
            // Hybrid Intranet / Offline Mesh Group Delivery (0% Internet!)
            val myStorage = CallStorage(ctx)
            val myId = currentPhone.ifBlank { myStorage.getUserId() }
            val myName = myStorage.getUserName().ifBlank { myId }
            if (!OfflineNearbyMeshManager.isActive.value) {
                OfflineNearbyMeshManager.start(ctx, myName, myId)
            }
            val localRoomMsg = RoomMessage(
                id = id,
                roomId = roomId,
                senderPhone = myId,
                senderName = myName,
                text = text,
                kind = MessageKind.fromRaw(kind),
                timestampMillis = System.currentTimeMillis()
            )
            _rooms.update { list ->
                list.map { r ->
                    if (r.id == roomId && r.messages.none { it.id == id }) {
                        r.copy(messages = (r.messages + localRoomMsg).takeLast(120))
                    } else r
                }
            }
            myStorage.saveRooms(_rooms.value)
            OfflineNearbyMeshManager.sendOfflineGroupMessage(
                roomId = roomId,
                msgId = id,
                senderId = myId,
                senderName = myName,
                encryptedBody = wireText,
                kindRaw = kind,
                timestampMillis = localRoomMsg.timestampMillis
            )
        }
    }

    fun sendGroupCallRaiseHand(roomId: String, raised: Boolean) {
        signalingClient?.sendGroupCallRaiseHand(roomId, raised)
    }

    fun sendUpdateRoomPermissions(
        roomId: String,
        allowMemberMedia: Boolean,
        allowMemberPolls: Boolean,
        signChannelMessages: Boolean,
        requireJoinApproval: Boolean
    ) {
        signalingClient?.sendUpdateRoomPermissions(roomId, allowMemberMedia, allowMemberPolls, signChannelMessages, requireJoinApproval)
    }

    fun sendToggleMuteMember(roomId: String, memberPhone: String) {
        signalingClient?.sendToggleMuteMember(roomId, memberPhone)
    }

    fun sendRevokeRoomInvite(roomId: String) {
        signalingClient?.sendRevokeRoomInvite(roomId)
    }

    fun sendHandleJoinRequest(roomId: String, targetPhone: String, approve: Boolean) {
        signalingClient?.sendHandleJoinRequest(roomId, targetPhone, approve)
    }

    fun sendPinRoomMessage(roomId: String, messageId: String?) {
        signalingClient?.sendPinRoomMessage(roomId, messageId)
    }

    fun sendDeleteRoomMessage(roomId: String, messageId: String) {
        signalingClient?.sendDeleteRoomMessage(roomId, messageId)
    }

    fun sendReactRoomMessage(roomId: String, messageId: String, emoji: String) {
        signalingClient?.sendReactRoomMessage(roomId, messageId, emoji)
    }

    fun sendAddRoomComment(roomId: String, messageId: String, text: String) {
        signalingClient?.sendAddRoomComment(roomId, messageId, text)
    }

    fun sendLeaveRoom(roomId: String) {
        appContext?.let { ctx ->
            val st = CallStorage(ctx)
            st.markRoomExplicitlyLeft(roomId)
            val remaining = _rooms.value.filterNot { it.id == roomId }
            _rooms.value = remaining
            st.saveRooms(remaining)
        }
        signalingClient?.sendLeaveRoom(roomId)
    }

    fun sendGroupCallAdminMute(roomId: String, targetUserId: String) {
        signalingClient?.sendGroupCallAdminMute(roomId, targetUserId)
    }

    fun sendGroupCallAdminKick(roomId: String, targetUserId: String) {
        signalingClient?.sendGroupCallAdminKick(roomId, targetUserId)
    }

    fun sendGroupCallStageMode(roomId: String, enabled: Boolean) {
        signalingClient?.sendGroupCallStageMode(roomId, enabled)
    }

    fun joinGroupCall(roomId: String, callType: CallType) {
        signalingClient?.sendJoinGroupCall(roomId, callType)
    }

    fun leaveGroupCall(roomId: String) {
        signalingClient?.sendLeaveGroupCall(roomId)
    }

    fun sendGroupCallOffer(roomId: String, targetUserId: String, sdp: SessionDescription) {
        signalingClient?.sendGroupCallOffer(roomId, targetUserId, sdp)
    }

    fun sendGroupCallAnswer(roomId: String, targetUserId: String, sdp: SessionDescription) {
        signalingClient?.sendGroupCallAnswer(roomId, targetUserId, sdp)
    }

    fun sendGroupCallIce(roomId: String, targetUserId: String, candidate: IceCandidate) {
        signalingClient?.sendGroupCallIce(roomId, targetUserId, candidate)
    }

    fun sendGroupCallMediaState(roomId: String, isMuted: Boolean, isCameraOn: Boolean) {
        signalingClient?.sendGroupCallMediaState(roomId, isMuted, isCameraOn)
    }

    fun sendVotePoll(roomId: String, messageId: String, optionIndex: Int) {
        signalingClient?.sendVotePoll(roomId, messageId, optionIndex)
    }

    private fun handleIncomingOfflineCallSignal(ctx: Context, signalJson: String) {
        val obj = runCatching { JSONObject(signalJson) }.getOrNull() ?: return
        val type = obj.optString("type")
        val storage = CallStorage(ctx)
        when (type) {
            "CALL_INVITE" -> {
                val callId = obj.optString("callId")
                val callerId = obj.optString("callerId")
                val callerName = obj.optString("callerName", callerId)
                val callType = if (obj.optString("callType") == "VIDEO") CallType.VIDEO else CallType.AUDIO
                if (callId.isBlank() || callerId.isBlank() || storage.isPhoneBlocked(callerId)) return
                val resolved = CallStorage.findSavedContactName(callerId, storage.getSavedContactsMap()) ?: callerName
                val info = IncomingCallInfo(callId, callerId, resolved, callType)
                CallNotificationManager.showIncomingCallNotification(ctx, callId, callerId, resolved, callType)
                callDelegate?.onIncomingCall(info)
            }
            "CALL_ACCEPT" -> {
                callDelegate?.onCallAccepted(obj.optString("callId"), obj.optString("calleeId"))
            }
            "CALL_REJECT" -> {
                callDelegate?.onCallRejected(obj.optString("callId"), "تم رفض المكالمة المحلية")
            }
            "CALL_END" -> {
                CallNotificationManager.cancelIncomingNotification(ctx)
                callDelegate?.onCallEnded(obj.optString("callId"))
            }
            "OFFER" -> {
                val from = obj.optString("from")
                val sdpStr = obj.optString("sdp")
                if (from.isNotBlank() && sdpStr.isNotBlank()) {
                    callDelegate?.onOfferReceived(from, SessionDescription(SessionDescription.Type.OFFER, sdpStr))
                }
            }
            "ANSWER" -> {
                val from = obj.optString("from")
                val sdpStr = obj.optString("sdp")
                if (from.isNotBlank() && sdpStr.isNotBlank()) {
                    callDelegate?.onAnswerReceived(from, SessionDescription(SessionDescription.Type.ANSWER, sdpStr))
                }
            }
            "ICE" -> {
                val from = obj.optString("from")
                val sdpMid = obj.optString("sdpMid")
                val sdpMLineIndex = obj.optInt("sdpMLineIndex", 0)
                val cand = obj.optString("candidate")
                if (from.isNotBlank() && cand.isNotBlank()) {
                    callDelegate?.onIceCandidateReceived(from, IceCandidate(sdpMid, sdpMLineIndex, cand))
                }
            }
            "MEDIA_STATE" -> {
                callDelegate?.onRemoteMediaStateChanged(obj.optBoolean("muted", false), obj.optBoolean("cam", true))
            }
            "UPGRADE_VIDEO" -> {
                callDelegate?.onUpgradeToVideoReceived(obj.optString("from"), obj.optString("callId"))
            }
        }
    }

    fun sendCallRequest(callId: String, callerId: String, callerName: String, calleeId: String, callType: CallType) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendCallRequest(callId, callerId, callerName, calleeId, callType)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "CALL_INVITE")
                put("callId", callId)
                put("callerId", callerId)
                put("callerName", callerName)
                put("callType", if (callType == CallType.VIDEO) "VIDEO" else "AUDIO")
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(calleeId, json)
        }
    }

    fun sendAcceptCall(callId: String, callerId: String, calleeId: String) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendAcceptCall(callId, callerId, calleeId)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "CALL_ACCEPT")
                put("callId", callId)
                put("calleeId", calleeId)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(callerId, json)
        }
    }

    fun sendRejectCall(callId: String, callerId: String, calleeId: String) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendRejectCall(callId, callerId, calleeId)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "CALL_REJECT")
                put("callId", callId)
                put("calleeId", calleeId)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(callerId, json)
        }
    }

    fun sendEndCall(callId: String, targetUserId: String) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendEndCall(callId, targetUserId)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "CALL_END")
                put("callId", callId)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(targetUserId, json)
        }
    }

    fun sendOffer(targetUserId: String, callId: String, sdp: SessionDescription, renegotiate: Boolean = false) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendOffer(targetUserId, callId, sdp, renegotiate)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "OFFER")
                put("callId", callId)
                put("from", currentPhone)
                put("sdp", sdp.description)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(targetUserId, json)
        }
    }

    fun sendAnswer(targetUserId: String, callId: String, sdp: SessionDescription) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendAnswer(targetUserId, callId, sdp)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "ANSWER")
                put("callId", callId)
                put("from", currentPhone)
                put("sdp", sdp.description)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(targetUserId, json)
        }
    }

    fun sendIceCandidate(targetUserId: String, callId: String, candidate: IceCandidate) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendIceCandidate(targetUserId, callId, candidate)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "ICE")
                put("callId", callId)
                put("from", currentPhone)
                put("sdpMid", candidate.sdpMid)
                put("sdpMLineIndex", candidate.sdpMLineIndex)
                put("candidate", candidate.sdp)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(targetUserId, json)
        }
    }

    fun sendMediaState(targetUserId: String, isMuted: Boolean, isCameraOn: Boolean) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendMediaState(targetUserId, isMuted, isCameraOn)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "MEDIA_STATE")
                put("muted", isMuted)
                put("cam", isCameraOn)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(targetUserId, json)
        }
    }

    fun sendUpgradeToVideo(targetUserId: String, callId: String) {
        if (signalingClient?.isConnected() == true) {
            signalingClient?.sendUpgradeToVideo(targetUserId, callId)
        } else if (OfflineNearbyMeshManager.isActive.value) {
            val json = JSONObject().apply {
                put("type", "UPGRADE_VIDEO")
                put("callId", callId)
                put("from", currentPhone)
            }.toString()
            OfflineNearbyMeshManager.sendOfflineCallSignal(targetUserId, json)
        }
    }

    fun sendFcmTokenUpdate(userId: String, fcmToken: String) {
        signalingClient?.sendFcmTokenUpdate(userId, fcmToken)
    }

    fun sendDirectMessage(id: String, toUserId: String, text: String, timestamp: Long) {
        signalingClient?.sendDirectMessage(id, toUserId, text, timestamp)
    }

    fun sendTyping(toUserId: String, isTyping: Boolean) {
        signalingClient?.sendTyping(toUserId, isTyping)
    }

    fun sendMessageRead(toUserId: String, lastMessageId: String = "") {
        signalingClient?.sendMessageRead(toUserId, lastMessageId)
    }

    fun requestActiveSessions() {
        signalingClient?.sendRequestActiveSessions()
    }

    fun revokeSession(sessionId: String) {
        signalingClient?.sendRevokeSession(sessionId)
    }

    fun registerOpaqueQrToken(token: String) {
        signalingClient?.sendRegisterQrToken(token)
    }

    fun resolveOpaqueQrToken(token: String) {
        signalingClient?.sendResolveQrToken(token)
    }

    fun requestProximityGraph(passProof: String) {
        val recent = OfflineNearbyMeshManager.getRecentNearbyHashes()
        if (recent.isNotEmpty()) {
            signalingClient?.sendMeshNearbyHashes(recent)
        }
        signalingClient?.requestProximityGraph(passProof)
    }

    fun notifyMessagesChanged() {
        _messagesVersion.update { it + 1 }
    }

    @Synchronized
    fun disconnectAll() {
        signalingClient?.disconnect()
        signalingClient = null
        currentPhone = ""
        _isConnected.value = false
        _onlineUsers.value = emptyList()
        _typingPeers.value = emptySet()
    }

    private fun fetchAuthTokenIfEnabled(serverUrl: String, userId: String, userName: String): String? {
        return runCatching {
            val base = serverUrl.trimEnd('/')
            val crypto = appContext?.let { getCrypto(it) }
            val myPubKey = crypto?.getDevicePublicKeyBase64()
            val nonce = runCatching {
                val chConn = com.example.webrtccall.security.TlsPinningHelper.openSecureConnection("$base/api/auth/challenge", 5000, 5000).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                chConn.outputStream.use { it.write(JSONObject().put("userId", userId).toString().toByteArray()) }
                val chText = chConn.inputStream.bufferedReader().use { it.readText() }
                chConn.disconnect()
                JSONObject(chText).optString("nonce").takeIf { it.isNotBlank() }
            }.getOrNull()
            val signature = if (!nonce.isNullOrBlank()) crypto?.signAuthChallenge(nonce) else null

            val conn = com.example.webrtccall.security.TlsPinningHelper.openSecureConnection("$base/api/auth/token", 5000, 5000).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject().apply {
                put("userId", userId)
                put("name", userName)
                if (!myPubKey.isNullOrBlank()) put("publicKey", myPubKey)
                if (!signature.isNullOrBlank()) put("challengeSignature", signature)
            }.toString()
            conn.outputStream.use { it.write(body.toByteArray()) }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(text)
            json.optString("token").takeIf { it.isNotBlank() && it != "null" }
        }.onFailure {
            Log.d(TAG, "Auth token fetch skipped or unavailable")
        }.getOrNull()
    }

    private const val TAG = "AppConnectionManager"
}

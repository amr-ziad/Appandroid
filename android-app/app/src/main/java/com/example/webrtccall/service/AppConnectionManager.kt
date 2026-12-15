package com.example.webrtccall.service

import android.content.Context
import android.util.Log
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.IncomingCallInfo
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.signaling.SignalingClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription
import java.net.HttpURLConnection
import java.net.URL

/**
 * Application-wide persistent Socket.IO connection manager.
 * Stays alive inside CallBackgroundService even when MainActivity is closed,
 * ensuring incoming calls ring immediately and chat messages arrive with notifications.
 */
object AppConnectionManager {

    interface CallEventDelegate {
        fun onIncomingCall(info: IncomingCallInfo)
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
    private var currentPhone: String = ""

    @Volatile
    private var callDelegate: CallEventDelegate? = null

    @Volatile
    var activeChatPeerPhone: String? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _onlineUsers = MutableStateFlow<List<OnlineUser>>(emptyList())
    val onlineUsers: StateFlow<List<OnlineUser>> = _onlineUsers.asStateFlow()

    private val _typingPeers = MutableStateFlow<Set<String>>(emptySet())
    val typingPeers: StateFlow<Set<String>> = _typingPeers.asStateFlow()

    private val _messagesVersion = MutableStateFlow(0L)
    val messagesVersion: StateFlow<Long> = _messagesVersion.asStateFlow()

    fun setCallDelegate(delegate: CallEventDelegate?) {
        callDelegate = delegate
    }

    fun isSocketConnected(): Boolean = signalingClient?.isConnected() == true

    @Synchronized
    fun ensureConnected(context: Context, forceReconnect: Boolean = false) {
        val ctx = context.applicationContext
        appContext = ctx
        val storage = CallStorage(ctx)
        if (!storage.isLoggedIn()) return

        val phone = storage.getUserId()
        val name = storage.getUserName().ifBlank { phone }
        val serverUrl = storage.getServerUrl()

        if (!forceReconnect && signalingClient != null && currentPhone == phone && signalingClient?.isConnected() == true) {
            return
        }

        currentPhone = phone
        scope.launch {
            val authToken = fetchAuthTokenIfEnabled(serverUrl, phone, name)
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
        signalingClient?.disconnect()
        signalingClient = SignalingClient(
            serverUrl = serverUrl,
            listener = object : SignalingClient.Listener {
                override fun onConnectionChanged(connected: Boolean) {
                    _isConnected.value = connected
                }

                override fun onOnlineUsersUpdated(users: List<OnlineUser>) {
                    _onlineUsers.value = users.filter { it.userId != phone }
                }

                override fun onIncomingCall(info: IncomingCallInfo) {
                    // Always fire native full-screen incoming call notification (rings even when app is closed!)
                    CallNotificationManager.showIncomingCallNotification(
                        context = ctx,
                        callId = info.callId,
                        callerId = info.callerId,
                        callerName = info.callerName,
                        callType = info.callType
                    )
                    callDelegate?.onIncomingCall(info)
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
                    text: String,
                    timestamp: Long
                ) {
                    val normFrom = CallStorage.normalizePhone(fromUserId)
                    val isViewingChat = activeChatPeerPhone != null &&
                        CallStorage.normalizePhone(activeChatPeerPhone!!) == normFrom

                    val msg = DirectMessage(
                        id = id,
                        peerPhone = normFrom,
                        peerName = fromName.ifBlank { normFrom },
                        text = text,
                        isFromMe = false,
                        timestampMillis = timestamp,
                        isDelivered = true,
                        isRead = isViewingChat
                    )
                    storage.addDirectMessage(msg)

                    if (isViewingChat) {
                        storage.markThreadRead(normFrom)
                        signalingClient?.sendMessageRead(normFrom, id)
                    } else {
                        CallNotificationManager.showChatMessageNotification(
                            context = ctx,
                            peerPhone = normFrom,
                            peerName = msg.peerName,
                            messageText = text
                        )
                    }
                    _messagesVersion.update { it + 1 }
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
            }
        )
        signalingClient?.connect(phone, name, storage.getFcmToken(), authToken)
    }

    fun sendCallRequest(callId: String, callerId: String, callerName: String, calleeId: String, callType: CallType) {
        signalingClient?.sendCallRequest(callId, callerId, callerName, calleeId, callType)
    }

    fun sendAcceptCall(callId: String, callerId: String, calleeId: String) {
        signalingClient?.sendAcceptCall(callId, callerId, calleeId)
    }

    fun sendRejectCall(callId: String, callerId: String, calleeId: String) {
        signalingClient?.sendRejectCall(callId, callerId, calleeId)
    }

    fun sendEndCall(callId: String, targetUserId: String) {
        signalingClient?.sendEndCall(callId, targetUserId)
    }

    fun sendOffer(targetUserId: String, callId: String, sdp: SessionDescription, renegotiate: Boolean = false) {
        signalingClient?.sendOffer(targetUserId, callId, sdp, renegotiate)
    }

    fun sendAnswer(targetUserId: String, callId: String, sdp: SessionDescription) {
        signalingClient?.sendAnswer(targetUserId, callId, sdp)
    }

    fun sendIceCandidate(targetUserId: String, callId: String, candidate: IceCandidate) {
        signalingClient?.sendIceCandidate(targetUserId, callId, candidate)
    }

    fun sendMediaState(targetUserId: String, isMuted: Boolean, isCameraOn: Boolean) {
        signalingClient?.sendMediaState(targetUserId, isMuted, isCameraOn)
    }

    fun sendUpgradeToVideo(targetUserId: String, callId: String) {
        signalingClient?.sendUpgradeToVideo(targetUserId, callId)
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
            val conn = (URL("$base/api/auth/token").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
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
        }.onFailure {
            Log.d(TAG, "Auth token fetch skipped or unavailable")
        }.getOrNull()
    }

    private const val TAG = "AppConnectionManager"
}

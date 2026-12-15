package com.example.webrtccall.signaling

import android.util.Log
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.IncomingCallInfo
import com.example.webrtccall.model.OnlineUser
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

class SignalingClient(
    private val serverUrl: String,
    private val listener: Listener
) {
    interface Listener {
        fun onConnectionChanged(connected: Boolean)
        fun onOnlineUsersUpdated(users: List<OnlineUser>)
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
        fun onDirectMessageReceived(
            id: String,
            fromUserId: String,
            fromName: String,
            text: String,
            timestamp: Long
        )
        fun onMessageDelivered(id: String, toUserId: String)
        fun onPeerTyping(fromUserId: String, isTyping: Boolean)
        fun onPeerMessageRead(fromUserId: String)
    }

    private var socket: Socket? = null

    fun connect(
        userId: String,
        userName: String,
        fcmToken: String? = null,
        authToken: String? = null
    ) {
        disconnect()
        try {
            val optionsBuilder = IO.Options.builder()
                .setReconnection(true)
                .setReconnectionAttempts(Int.MAX_VALUE)
                .setReconnectionDelay(1500)
            if (!authToken.isNullOrBlank()) {
                optionsBuilder.setAuth(mapOf("token" to authToken))
            }
            val options = optionsBuilder.build()

            socket = IO.socket(serverUrl, options).apply {
                on(Socket.EVENT_CONNECT) {
                    Log.d(TAG, "Socket connected to $serverUrl")
                    listener.onConnectionChanged(true)
                    val payload = JSONObject().apply {
                        put("userId", userId)
                        put("name", userName)
                        if (!fcmToken.isNullOrBlank()) put("fcmToken", fcmToken)
                    }
                    emit("register", payload)
                }

                on(Socket.EVENT_DISCONNECT) {
                    Log.d(TAG, "Socket disconnected")
                    listener.onConnectionChanged(false)
                }

                on("online-users") { args ->
                    val arr = args.firstOrNull() as? JSONArray ?: return@on
                    val users = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            add(
                                OnlineUser(
                                    userId = obj.optString("userId"),
                                    name = obj.optString("name"),
                                    inCall = obj.optBoolean("inCall", false)
                                )
                            )
                        }
                    }
                    listener.onOnlineUsersUpdated(users)
                }

                on("incoming-call") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onIncomingCall(
                        IncomingCallInfo(
                            callId = obj.optString("callId"),
                            callerId = obj.optString("callerId"),
                            callerName = obj.optString("callerName"),
                            callType = CallType.fromRaw(obj.optString("callType"))
                        )
                    )
                }

                on("call-accepted") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onCallAccepted(
                        callId = obj.optString("callId"),
                        calleeId = obj.optString("calleeId")
                    )
                }

                on("call-rejected") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onCallRejected(
                        callId = obj.optString("callId"),
                        reason = obj.optString("reason", "declined")
                    )
                }

                on("call-busy") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onCallBusy(obj.optString("callId"))
                }

                on("call-unavailable") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onCallUnavailable(
                        callId = obj.optString("callId"),
                        reason = obj.optString("reason", "Offline")
                    )
                }

                on("call-ended") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onCallEnded(obj.optString("callId"))
                }

                on("offer") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val fromUserId = obj.optString("fromUserId")
                    val sdpStr = obj.optString("sdp")
                    listener.onOfferReceived(
                        fromUserId,
                        SessionDescription(SessionDescription.Type.OFFER, sdpStr)
                    )
                }

                on("answer") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val fromUserId = obj.optString("fromUserId")
                    val sdpStr = obj.optString("sdp")
                    listener.onAnswerReceived(
                        fromUserId,
                        SessionDescription(SessionDescription.Type.ANSWER, sdpStr)
                    )
                }

                on("ice-candidate") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val fromUserId = obj.optString("fromUserId")
                    val candObj = obj.optJSONObject("candidate") ?: return@on
                    val candidate = IceCandidate(
                        candObj.optString("sdpMid"),
                        candObj.optInt("sdpMLineIndex"),
                        candObj.optString("sdp")
                    )
                    listener.onIceCandidateReceived(fromUserId, candidate)
                }

                on("media-state") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onRemoteMediaStateChanged(
                        isMuted = obj.optBoolean("isMuted", false),
                        isCameraOn = obj.optBoolean("isCameraOn", true)
                    )
                }

                on("upgrade-to-video") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onUpgradeToVideoReceived(
                        fromUserId = obj.optString("fromUserId"),
                        callId = obj.optString("callId")
                    )
                }

                on("chat-message") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onDirectMessageReceived(
                        id = obj.optString("id"),
                        fromUserId = obj.optString("fromUserId"),
                        fromName = obj.optString("fromName"),
                        text = obj.optString("text"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                }

                on("message-delivered") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onMessageDelivered(
                        id = obj.optString("id"),
                        toUserId = obj.optString("toUserId")
                    )
                }

                on("typing") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onPeerTyping(
                        fromUserId = obj.optString("fromUserId"),
                        isTyping = obj.optBoolean("isTyping", false)
                    )
                }

                on("message-read") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onPeerMessageRead(obj.optString("fromUserId"))
                }

                connect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect socket", e)
            listener.onConnectionChanged(false)
        }
    }

    fun sendCallRequest(
        callId: String,
        callerId: String,
        callerName: String,
        calleeId: String,
        callType: CallType
    ) {
        socket?.emit("call-user", JSONObject().apply {
            put("callId", callId)
            put("callerId", callerId)
            put("callerName", callerName)
            put("calleeId", calleeId)
            put("callType", callType.raw)
        })
    }

    fun sendAcceptCall(callId: String, callerId: String, calleeId: String) {
        socket?.emit("accept-call", JSONObject().apply {
            put("callId", callId)
            put("callerId", callerId)
            put("calleeId", calleeId)
        })
    }

    fun sendRejectCall(callId: String, callerId: String, calleeId: String, reason: String = "declined") {
        socket?.emit("reject-call", JSONObject().apply {
            put("callId", callId)
            put("callerId", callerId)
            put("calleeId", calleeId)
            put("reason", reason)
        })
    }

    fun sendEndCall(callId: String, targetUserId: String) {
        socket?.emit("end-call", JSONObject().apply {
            put("callId", callId)
            put("targetUserId", targetUserId)
        })
    }

    fun sendOffer(
        targetUserId: String,
        callId: String,
        sdp: SessionDescription,
        renegotiate: Boolean = false
    ) {
        socket?.emit("offer", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callId", callId)
            put("sdp", sdp.description)
            put("renegotiate", renegotiate)
        })
    }

    fun sendUpgradeToVideo(targetUserId: String, callId: String) {
        socket?.emit("upgrade-to-video", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callId", callId)
        })
    }

    fun sendAnswer(targetUserId: String, callId: String, sdp: SessionDescription) {
        socket?.emit("answer", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callId", callId)
            put("sdp", sdp.description)
        })
    }

    fun sendIceCandidate(targetUserId: String, callId: String, candidate: IceCandidate) {
        socket?.emit("ice-candidate", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callId", callId)
            put("candidate", JSONObject().apply {
                put("sdpMid", candidate.sdpMid)
                put("sdpMLineIndex", candidate.sdpMLineIndex)
                put("sdp", candidate.sdp)
            })
        })
    }

    fun sendMediaState(targetUserId: String, isMuted: Boolean, isCameraOn: Boolean) {
        socket?.emit("media-state", JSONObject().apply {
            put("targetUserId", targetUserId)
            put("isMuted", isMuted)
            put("isCameraOn", isCameraOn)
        })
    }

    fun sendFcmTokenUpdate(userId: String, fcmToken: String) {
        socket?.emit("update-fcm-token", JSONObject().apply {
            put("userId", userId)
            put("fcmToken", fcmToken)
        })
    }

    fun sendDirectMessage(id: String, toUserId: String, text: String, timestamp: Long) {
        socket?.emit("send-message", JSONObject().apply {
            put("id", id)
            put("toUserId", toUserId)
            put("text", text)
            put("timestamp", timestamp)
        })
    }

    fun sendTyping(toUserId: String, isTyping: Boolean) {
        socket?.emit("typing", JSONObject().apply {
            put("toUserId", toUserId)
            put("isTyping", isTyping)
        })
    }

    fun sendMessageRead(toUserId: String, lastMessageId: String = "") {
        socket?.emit("message-read", JSONObject().apply {
            put("toUserId", toUserId)
            put("lastMessageId", lastMessageId)
        })
    }

    fun isConnected(): Boolean = socket?.connected() == true

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
    }

    companion object {
        private const val TAG = "SignalingClient"
    }
}

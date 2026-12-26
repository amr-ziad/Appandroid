package com.example.webrtccall.signaling

import android.util.Log
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.GroupCallPeer
import com.example.webrtccall.model.IncomingCallInfo
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.OnlineUser
import com.example.webrtccall.model.PollOptionItem
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.model.StoryItem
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
        fun onHealthPongReceived(rttMs: Int)
        fun onOnlineUsersUpdated(users: List<OnlineUser>)
        fun onPresenceUpdated(user: OnlineUser)
        fun onContactJoined(user: OnlineUser) {}
        fun onUsernameLookupResult(found: Boolean, user: OnlineUser?, username: String) {}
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
        fun onDirectMessageReceived(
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
        )
        fun onMessageDelivered(id: String, toUserId: String)
        fun onPeerTyping(fromUserId: String, isTyping: Boolean)
        fun onPeerMessageRead(fromUserId: String)
        fun onMessageEdited(fromUserId: String, messageId: String, newText: String)
        fun onMessageDeleted(fromUserId: String, messageId: String)
        fun onMessageReacted(fromUserId: String, messageId: String, emoji: String)
        fun onRoomsListUpdated(rooms: List<ChatRoom>)
        fun onRoomMessageReceived(message: RoomMessage)
        fun onRoomPollUpdated(roomId: String, messageId: String, options: List<PollOptionItem>)
        fun onRoomKeyReceived(roomId: String, fromUserId: String, senderPublicKey: String?, encryptedKey: String) {}
        fun onGroupCallPeers(roomId: String, peers: List<GroupCallPeer>) {}
        fun onGroupCallPeerJoined(roomId: String, peer: GroupCallPeer) {}
        fun onGroupCallPeerLeft(roomId: String, userId: String) {}
        fun onGroupCallOffer(roomId: String, fromUserId: String, sdp: SessionDescription) {}
        fun onGroupCallAnswer(roomId: String, fromUserId: String, sdp: SessionDescription) {}
        fun onGroupCallIce(roomId: String, fromUserId: String, candidate: IceCandidate) {}
        fun onGroupCallMediaState(roomId: String, userId: String, isMuted: Boolean, isCameraOn: Boolean) {}
        fun onGroupCallRaiseHand(roomId: String, userId: String, raised: Boolean) {}
        fun onGroupCallForceMuted(roomId: String) {}
        fun onGroupCallKicked(roomId: String) {}
        fun onGroupCallStageMode(roomId: String, enabled: Boolean) {}
        fun onStoriesListUpdated(stories: List<StoryItem>) {}
        fun onStoryAdded(story: StoryItem) {}
        fun onAuthError(reason: String) {}
        fun onAuthPendingApproval(requestId: String, message: String) {}
        fun onDeviceLoginRequest(request: com.example.webrtccall.model.DeviceLoginRequest) {}
        fun onSessionTransferred(reason: String) {}
        fun onActiveSessionsUpdated(sessions: List<com.example.webrtccall.model.ActiveSessionItem>) {}
        fun onSealedMessageReceived(id: String, sealedEnvelope: String, timestamp: Long) {}
        fun onQrTokenResolved(found: Boolean, userId: String?, name: String?, publicKey: String?) {}
        fun onMeshDownlinkEnvelope(id: String, recipientHash: String, toUserId: String, sealedEnvelope: String, timestamp: Long) {}
        fun onProximityGraphReceived(authorized: Boolean, reason: String, links: List<com.example.webrtccall.service.WaslMeshProtocol.ProximityLinkItem>) {}
    }

    private var socket: Socket? = null

    fun connect(
        userId: String,
        userName: String,
        fcmToken: String? = null,
        authToken: String? = null,
        publicKey: String? = null,
        recoveryKey: String? = null,
        recoveryKeyHash: String? = null,
        signChallenge: (String) -> String? = { null }
    ) {
        disconnect()
        try {
            val pinnedClient = com.example.webrtccall.security.TlsPinningHelper.createPinnedOkHttpClient(serverUrl)
            val optionsBuilder = IO.Options.builder()
                .setReconnection(true)
                .setReconnectionAttempts(Int.MAX_VALUE)
                .setReconnectionDelay(600)
                .setReconnectionDelayMax(3000)
            if (!authToken.isNullOrBlank()) {
                optionsBuilder.setAuth(mapOf("token" to authToken))
            }
            val options = optionsBuilder.build().apply {
                callFactory = pinnedClient
                webSocketFactory = pinnedClient
            }

            socket = IO.socket(serverUrl, options).apply {
                on(Socket.EVENT_CONNECT) {
                    Log.d(TAG, "Socket connected to $serverUrl — requesting ECDSA auth challenge")
                    listener.onConnectionChanged(true)
                    emit("request-auth-challenge", JSONObject().apply {
                        put("userId", userId)
                    })
                }

                on("auth-challenge") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val nonce = obj.optString("nonce")
                    val signature = if (nonce.isNotBlank()) signChallenge(nonce) else null
                    val payload = JSONObject().apply {
                        put("userId", userId)
                        put("name", userName)
                        if (!fcmToken.isNullOrBlank()) put("fcmToken", fcmToken)
                        if (!publicKey.isNullOrBlank()) put("publicKey", publicKey)
                        if (!signature.isNullOrBlank()) put("challengeSignature", signature)
                        if (!recoveryKey.isNullOrBlank()) put("recoveryKey", recoveryKey)
                        if (!recoveryKeyHash.isNullOrBlank()) put("recoveryKeyHash", recoveryKeyHash)
                    }
                    emit("register", payload)
                }

                on("auth-error") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onAuthError(obj.optString("reason", "تعذّر التحقق من هوية الجهاز"))
                }

                on("auth-pending-approval") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onAuthPendingApproval(
                        obj.optString("requestId"),
                        obj.optString("message", "بانتظار موافقة جهازك الأصلي...")
                    )
                }

                on("device-login-request") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onDeviceLoginRequest(
                        com.example.webrtccall.model.DeviceLoginRequest(
                            requestId = obj.optString("requestId"),
                            userId = obj.optString("userId"),
                            deviceLabel = obj.optString("deviceLabel", "جهاز جديد يحاول الدخول برقمك"),
                            timestampMillis = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }

                on("session-transferred") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onSessionTransferred(obj.optString("reason", "تم نقل الجلسة إلى جهاز آخر"))
                }

                on("sealed-message") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val env = obj.optString("sealedEnvelope")
                    if (env.isNotBlank()) {
                        listener.onSealedMessageReceived(
                            id = obj.optString("id"),
                            sealedEnvelope = env,
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    }
                }

                on("mesh-downlink-envelope") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val env = obj.optString("sealedEnvelope")
                    val recipientHash = obj.optString("recipientHash")
                    if (env.isNotBlank() && recipientHash.isNotBlank()) {
                        listener.onMeshDownlinkEnvelope(
                            id = obj.optString("id"),
                            recipientHash = recipientHash,
                            toUserId = obj.optString("toUserId"),
                            sealedEnvelope = env,
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    }
                }

                on("mesh-proximity-graph-response") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val authorized = obj.optBoolean("authorized", false)
                    val reason = obj.optString("reason", "")
                    val arr = obj.optJSONArray("links")
                    val list = mutableListOf<com.example.webrtccall.service.WaslMeshProtocol.ProximityLinkItem>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val it = arr.optJSONObject(i) ?: continue
                            list.add(
                                com.example.webrtccall.service.WaslMeshProtocol.ProximityLinkItem(
                                    bridgeUserId = it.optString("bridgeUserId"),
                                    bridgeName = it.optString("bridgeName"),
                                    bridgeOnline = it.optBoolean("bridgeOnline", false),
                                    targetUserId = it.optString("targetUserId"),
                                    targetName = it.optString("targetName"),
                                    targetHash = it.optString("targetHash"),
                                    targetOnline = it.optBoolean("targetOnline", false),
                                    lastSeenMillis = it.optLong("lastSeenMillis", System.currentTimeMillis()),
                                    transport = it.optString("transport", "جسر إنترنت")
                                )
                            )
                        }
                    }
                    listener.onProximityGraphReceived(authorized, reason, list)
                }

                on("qr-token-resolved") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val found = obj.optBoolean("found", false)
                    listener.onQrTokenResolved(
                        found = found,
                        userId = obj.optString("userId").takeIf { it.isNotBlank() && it != "null" },
                        name = obj.optString("name").takeIf { it.isNotBlank() && it != "null" },
                        publicKey = obj.optString("publicKey").takeIf { it.isNotBlank() && it != "null" }
                    )
                }

                on("active-sessions-list") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val arr = obj.optJSONArray("sessions") ?: JSONArray()
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            add(
                                com.example.webrtccall.model.ActiveSessionItem(
                                    sessionId = item.optString("sessionId"),
                                    deviceId = item.optString("deviceId"),
                                    deviceName = item.optString("deviceName", "جهاز أندرويد"),
                                    platform = item.optString("platform", "Android"),
                                    connectedAtMillis = item.optLong("connectedAt", System.currentTimeMillis()),
                                    lastSeenMillis = item.optLong("lastSeen", System.currentTimeMillis()),
                                    isCurrent = item.optBoolean("isCurrent", false)
                                )
                            )
                        }
                    }
                    listener.onActiveSessionsUpdated(list)
                }

                on(Socket.EVENT_DISCONNECT) {
                    Log.d(TAG, "Socket disconnected")
                    listener.onConnectionChanged(false)
                }

                on(Socket.EVENT_CONNECT_ERROR) { args ->
                    val err = args.firstOrNull()
                    Log.w(TAG, "Socket connect error: $err")
                    listener.onConnectionChanged(false)
                }

                on("pong-health") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val sentAt = obj.optLong("sentAt", 0L)
                    if (sentAt > 0L) {
                        val rtt = (System.currentTimeMillis() - sentAt).toInt().coerceAtLeast(1)
                        listener.onHealthPongReceived(rtt)
                    }
                }

                on("contacts-presence") { args ->
                    val arr = args.firstOrNull() as? JSONArray ?: return@on
                    val users = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            add(parsePresenceUser(obj))
                        }
                    }
                    listener.onOnlineUsersUpdated(users)
                }

                on("presence-update") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onPresenceUpdated(parsePresenceUser(obj))
                }

                on("contact-joined") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onContactJoined(parsePresenceUser(obj))
                }

                on("username-lookup-result") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val found = obj.optBoolean("found", false)
                    val userObj = obj.optJSONObject("user")
                    listener.onUsernameLookupResult(
                        found = found,
                        user = userObj?.let { parsePresenceUser(it) },
                        username = obj.optString("username")
                    )
                }

                on("online-users") { args ->
                    val arr = args.firstOrNull() as? JSONArray ?: return@on
                    val users = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            add(parsePresenceUser(obj))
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

                on("call-ringing") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onCallRinging(
                        callId = obj.optString("callId"),
                        calleeId = obj.optString("calleeId")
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
                        senderPublicKey = obj.optString("senderPublicKey").takeIf { it.isNotBlank() && it != "null" },
                        kind = obj.optString("kind", "text"),
                        text = obj.optString("text"),
                        replyToId = obj.optString("replyToId").takeIf { it.isNotBlank() && it != "null" },
                        replyToPreview = obj.optString("replyToPreview").takeIf { it.isNotBlank() && it != "null" },
                        expiresAt = obj.optLong("expiresAt", 0L).takeIf { it > 0L },
                        durationSec = obj.optInt("durationSec", 0),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                }

                on("message-edited") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onMessageEdited(
                        fromUserId = obj.optString("fromUserId"),
                        messageId = obj.optString("messageId"),
                        newText = obj.optString("newText")
                    )
                }

                on("message-deleted") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onMessageDeleted(
                        fromUserId = obj.optString("fromUserId"),
                        messageId = obj.optString("messageId")
                    )
                }

                on("message-reacted") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onMessageReacted(
                        fromUserId = obj.optString("fromUserId"),
                        messageId = obj.optString("messageId"),
                        emoji = obj.optString("emoji")
                    )
                }

                on("rooms-list") { args ->
                    val arr = args.firstOrNull() as? JSONArray ?: return@on
                    val parsed = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val msgsArr = obj.optJSONArray("messages")
                            val msgs = buildList {
                                if (msgsArr != null) {
                                    for (j in 0 until msgsArr.length()) {
                                        msgsArr.optJSONObject(j)?.let { add(parseRoomMessage(it)) }
                                    }
                                }
                            }
                            val adminsArr = obj.optJSONArray("admins")
                            val admins = buildList {
                                if (adminsArr != null) {
                                    for (j in 0 until adminsArr.length()) add(adminsArr.optString(j))
                                }
                            }
                            val membersArr = obj.optJSONArray("members")
                            val members = buildList {
                                if (membersArr != null) {
                                    for (j in 0 until membersArr.length()) add(membersArr.optString(j))
                                }
                            }
                            val topicsArr = obj.optJSONArray("topics")
                            val topics = buildList {
                                if (topicsArr != null) {
                                    for (j in 0 until topicsArr.length()) add(topicsArr.optString(j))
                                }
                            }.ifEmpty { listOf("عام") }
                            val mutedArr = obj.optJSONArray("mutedMembers")
                            val mutedMembers = buildList {
                                if (mutedArr != null) {
                                    for (j in 0 until mutedArr.length()) add(mutedArr.optString(j))
                                }
                            }
                            val reqArr = obj.optJSONArray("pendingRequests")
                            val pendingReqs = buildList {
                                if (reqArr != null) {
                                    for (j in 0 until reqArr.length()) add(reqArr.optString(j))
                                }
                            }
                            val actArr = obj.optJSONArray("recentActions")
                            val recentActions = buildList {
                                if (actArr != null) {
                                    for (j in 0 until actArr.length()) add(actArr.optString(j))
                                }
                            }
                            add(
                                ChatRoom(
                                    id = obj.optString("id"),
                                    name = obj.optString("name"),
                                    description = obj.optString("description"),
                                    isChannel = obj.optBoolean("isChannel", false),
                                    ownerPhone = obj.optString("ownerPhone"),
                                    admins = admins,
                                    members = members,
                                    mutedMembers = mutedMembers,
                                    pendingRequests = pendingReqs,
                                    memberCount = obj.optInt("memberCount", members.size.coerceAtLeast(1)),
                                    slowModeSeconds = obj.optInt("slowModeSeconds", 0),
                                    protectContent = obj.optBoolean("protectContent", false),
                                    allowMemberMedia = obj.optBoolean("allowMemberMedia", true),
                                    allowMemberPolls = obj.optBoolean("allowMemberPolls", true),
                                    signChannelMessages = obj.optBoolean("signChannelMessages", true),
                                    requireJoinApproval = obj.optBoolean("requireJoinApproval", false),
                                    pinnedMessageId = obj.optString("pinnedMessageId").takeIf { it.isNotBlank() && it != "null" },
                                    recentActions = recentActions,
                                    inviteCode = obj.optString("inviteCode"),
                                    topics = topics,
                                    messages = msgs
                                )
                            )
                        }
                    }
                    listener.onRoomsListUpdated(parsed)
                }

                on("room-message") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onRoomMessageReceived(parseRoomMessage(obj))
                }

                on("room-key-received") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onRoomKeyReceived(
                        roomId = obj.optString("roomId"),
                        fromUserId = obj.optString("fromUserId"),
                        senderPublicKey = obj.optString("senderPublicKey").takeIf { it.isNotBlank() && it != "null" },
                        encryptedKey = obj.optString("encryptedKey")
                    )
                }

                on("room-poll-updated") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val opts = parsePollOptions(obj.optJSONArray("pollOptions"))
                    listener.onRoomPollUpdated(
                        roomId = obj.optString("roomId"),
                        messageId = obj.optString("messageId"),
                        options = opts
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

                on("group-call-peers") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val roomId = obj.optString("roomId")
                    val arr = obj.optJSONArray("peers")
                    val peers = buildList {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val p = arr.optJSONObject(i) ?: continue
                                add(
                                    GroupCallPeer(
                                        userId = p.optString("userId"),
                                        name = p.optString("name"),
                                        isMuted = p.optBoolean("isMuted", false),
                                        isCameraOn = p.optBoolean("isCameraOn", false)
                                    )
                                )
                            }
                        }
                    }
                    listener.onGroupCallPeers(roomId, peers)
                }

                on("group-call-peer-joined") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallPeerJoined(
                        roomId = obj.optString("roomId"),
                        peer = GroupCallPeer(
                            userId = obj.optString("userId"),
                            name = obj.optString("name"),
                            isMuted = obj.optBoolean("isMuted", false),
                            isCameraOn = obj.optBoolean("isCameraOn", false)
                        )
                    )
                }

                on("group-call-peer-left") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallPeerLeft(
                        roomId = obj.optString("roomId"),
                        userId = obj.optString("userId")
                    )
                }

                on("group-call-offer") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallOffer(
                        roomId = obj.optString("roomId"),
                        fromUserId = obj.optString("fromUserId"),
                        sdp = SessionDescription(SessionDescription.Type.OFFER, obj.optString("sdp"))
                    )
                }

                on("group-call-answer") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallAnswer(
                        roomId = obj.optString("roomId"),
                        fromUserId = obj.optString("fromUserId"),
                        sdp = SessionDescription(SessionDescription.Type.ANSWER, obj.optString("sdp"))
                    )
                }

                on("group-call-ice") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    val c = obj.optJSONObject("candidate") ?: return@on
                    listener.onGroupCallIce(
                        roomId = obj.optString("roomId"),
                        fromUserId = obj.optString("fromUserId"),
                        candidate = IceCandidate(
                            c.optString("sdpMid"),
                            c.optInt("sdpMLineIndex"),
                            c.optString("sdp")
                        )
                    )
                }

                on("group-call-media-state") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallMediaState(
                        roomId = obj.optString("roomId"),
                        userId = obj.optString("userId"),
                        isMuted = obj.optBoolean("isMuted", false),
                        isCameraOn = obj.optBoolean("isCameraOn", false)
                    )
                }

                on("group-call-raise-hand") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallRaiseHand(
                        roomId = obj.optString("roomId"),
                        userId = obj.optString("userId"),
                        raised = obj.optBoolean("raised", false)
                    )
                }

                on("group-call-force-muted") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallForceMuted(obj.optString("roomId"))
                }

                on("group-call-kicked") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallKicked(obj.optString("roomId"))
                }

                on("group-call-stage-mode") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onGroupCallStageMode(obj.optString("roomId"), obj.optBoolean("enabled", false))
                }

                on("stories-list") { args ->
                    val arr = args.firstOrNull() as? JSONArray ?: return@on
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { add(parseStory(it)) }
                        }
                    }
                    listener.onStoriesListUpdated(list)
                }

                on("story-added") { args ->
                    val obj = args.firstOrNull() as? JSONObject ?: return@on
                    listener.onStoryAdded(parseStory(obj))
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

    fun sendCallRinging(callId: String, callerId: String, calleeId: String) {
        socket?.emit("call-ringing", JSONObject().apply {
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

    fun sendDirectMessage(
        id: String,
        toUserId: String,
        text: String,
        timestamp: Long,
        kind: String = "text",
        replyToId: String? = null,
        replyToPreview: String? = null,
        expiresAt: Long? = null,
        durationSec: Int = 0
    ) {
        socket?.emit("send-message", JSONObject().apply {
            put("id", id)
            put("toUserId", toUserId)
            put("kind", kind)
            put("text", text)
            if (!replyToId.isNullOrBlank()) put("replyToId", replyToId)
            if (!replyToPreview.isNullOrBlank()) put("replyToPreview", replyToPreview)
            if (expiresAt != null) put("expiresAt", expiresAt)
            put("durationSec", durationSec)
            put("timestamp", timestamp)
        })
    }

    fun sendEditMessage(toUserId: String, messageId: String, newText: String) {
        socket?.emit("edit-message", JSONObject().apply {
            put("toUserId", toUserId)
            put("messageId", messageId)
            put("newText", newText)
        })
    }

    fun sendDeleteMessage(toUserId: String, messageId: String) {
        socket?.emit("delete-message", JSONObject().apply {
            put("toUserId", toUserId)
            put("messageId", messageId)
        })
    }

    fun sendReactMessage(toUserId: String, messageId: String, emoji: String) {
        socket?.emit("react-message", JSONObject().apply {
            put("toUserId", toUserId)
            put("messageId", messageId)
            put("emoji", emoji)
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

    fun sendSyncContacts(phones: List<String>, phoneHashes: List<String> = emptyList()) {
        if (phones.isEmpty() && phoneHashes.isEmpty()) return
        socket?.emit("sync-contacts", JSONObject().apply {
            if (phoneHashes.isNotEmpty()) put("phoneHashes", JSONArray(phoneHashes))
            if (phones.isNotEmpty()) put("phones", JSONArray(phones))
        })
    }

    fun sendLookupUsername(username: String) {
        val clean = username.trim().removePrefix("@")
        if (clean.isBlank()) return
        socket?.emit("lookup-username", JSONObject().apply { put("username", clean) })
    }

    fun sendUpdateProfile(
        name: String,
        username: String,
        bio: String,
        activePhotoBase64: String?,
        photoVisibility: String,
        lastSeenVisibility: String,
        callVisibility: String
    ) {
        socket?.emit("update-profile", JSONObject().apply {
            put("name", name)
            put("username", username)
            put("bio", bio)
            put("activePhoto", activePhotoBase64 ?: JSONObject.NULL)
            put("photoVisibility", photoVisibility)
            put("lastSeenVisibility", lastSeenVisibility)
            put("callVisibility", callVisibility)
        })
    }

    private fun parsePresenceUser(obj: JSONObject): OnlineUser = OnlineUser(
        userId = obj.optString("userId"),
        name = obj.optString("name"),
        username = obj.optString("username"),
        bio = obj.optString("bio"),
        avatarBase64 = obj.optString("avatarBase64").takeIf { it.isNotBlank() && it != "null" },
        isOnline = obj.optBoolean("isOnline", obj.optBoolean("online", true)),
        inCall = obj.optBoolean("inCall", false),
        lastSeenMillis = obj.optLong("lastSeen", 0L),
        publicKey = obj.optString("publicKey").takeIf { it.isNotBlank() && it != "null" }
    )

    fun sendBlockUser(targetUserId: String) {
        socket?.emit("block-user", JSONObject().apply { put("targetUserId", targetUserId) })
    }

    fun sendUnblockUser(targetUserId: String) {
        socket?.emit("unblock-user", JSONObject().apply { put("targetUserId", targetUserId) })
    }

    fun sendCreateRoom(name: String, isChannel: Boolean, members: List<String>) {
        socket?.emit("create-room", JSONObject().apply {
            put("name", name)
            put("isChannel", isChannel)
            put("members", JSONArray(members))
        })
    }

    fun sendAddRoomMember(roomId: String, memberPhone: String) {
        socket?.emit("add-room-member", JSONObject().apply {
            put("roomId", roomId)
            put("memberPhone", memberPhone)
        })
    }

    fun sendRemoveRoomMember(roomId: String, memberPhone: String) {
        socket?.emit("remove-room-member", JSONObject().apply {
            put("roomId", roomId)
            put("memberPhone", memberPhone)
        })
    }

    fun sendToggleRoomAdmin(roomId: String, memberPhone: String) {
        socket?.emit("toggle-room-admin", JSONObject().apply {
            put("roomId", roomId)
            put("memberPhone", memberPhone)
        })
    }

    fun sendUpdateRoomInfo(roomId: String, name: String, description: String) {
        socket?.emit("update-room-info", JSONObject().apply {
            put("roomId", roomId)
            put("name", name)
            put("description", description)
        })
    }

    fun sendUpdateRoomSettings(roomId: String, slowModeSeconds: Int, protectContent: Boolean) {
        socket?.emit("update-room-settings", JSONObject().apply {
            put("roomId", roomId)
            put("slowModeSeconds", slowModeSeconds)
            put("protectContent", protectContent)
        })
    }

    fun sendAddRoomTopic(roomId: String, topicName: String) {
        socket?.emit("add-room-topic", JSONObject().apply {
            put("roomId", roomId)
            put("topicName", topicName)
        })
    }

    fun sendJoinRoomByCode(inviteCode: String) {
        socket?.emit("join-room-by-code", JSONObject().apply {
            put("inviteCode", inviteCode)
        })
    }

    fun sendPublishStory(
        id: String,
        caption: String,
        imageBase64: String?,
        bgColorIndex: Int = 0,
        privacy: String = "contacts",
        durationHours: Int = 24
    ) {
        socket?.emit("publish-story", JSONObject().apply {
            put("id", id)
            put("caption", caption)
            put("bgColorIndex", bgColorIndex)
            put("privacy", privacy)
            put("durationHours", durationHours)
            if (!imageBase64.isNullOrBlank()) put("imageBase64", imageBase64)
        })
    }

    fun sendViewStory(storyId: String, ownerId: String) {
        socket?.emit("view-story", JSONObject().apply {
            put("storyId", storyId)
            put("ownerId", ownerId)
        })
    }

    fun sendDeleteStory(storyId: String) {
        socket?.emit("delete-story", JSONObject().apply {
            put("storyId", storyId)
        })
    }

    fun sendRespondDeviceApproval(requestId: String, approved: Boolean) {
        socket?.emit("respond-device-approval", JSONObject().apply {
            put("requestId", requestId)
            put("approved", approved)
        })
    }

    fun sendUpdateRecoveryHash(recoveryKeyHash: String) {
        socket?.emit("update-recovery-hash", JSONObject().apply {
            put("recoveryKeyHash", recoveryKeyHash)
        })
    }

    fun sendSyncFavorites(phones: List<String>) {
        socket?.emit("sync-favorites", JSONObject().apply {
            put("phones", JSONArray(phones))
        })
    }

    fun sendSyncRooms(rooms: List<ChatRoom>) {
        if (rooms.isEmpty()) return
        val arr = JSONArray()
        rooms.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("description", r.description)
                put("isChannel", r.isChannel)
                put("ownerPhone", r.ownerPhone)
                put("admins", JSONArray(r.admins))
                put("members", JSONArray(r.members))
                put("inviteCode", r.inviteCode)
                put("topics", JSONArray(r.topics))
                put("slowModeSeconds", r.slowModeSeconds)
                put("protectContent", r.protectContent)
                put("allowMemberMedia", r.allowMemberMedia)
                put("allowMemberPolls", r.allowMemberPolls)
                put("signChannelMessages", r.signChannelMessages)
                put("requireJoinApproval", r.requireJoinApproval)
            })
        }
        socket?.emit("sync-rooms", JSONObject().apply {
            put("rooms", arr)
        })
    }

    fun sendGroupCallRaiseHand(roomId: String, raised: Boolean) {
        socket?.emit("group-call-raise-hand", JSONObject().apply {
            put("roomId", roomId)
            put("raised", raised)
        })
    }

    fun sendUpdateRoomPermissions(
        roomId: String,
        allowMemberMedia: Boolean,
        allowMemberPolls: Boolean,
        signChannelMessages: Boolean,
        requireJoinApproval: Boolean
    ) {
        socket?.emit("update-room-permissions", JSONObject().apply {
            put("roomId", roomId)
            put("allowMemberMedia", allowMemberMedia)
            put("allowMemberPolls", allowMemberPolls)
            put("signChannelMessages", signChannelMessages)
            put("requireJoinApproval", requireJoinApproval)
        })
    }

    fun sendToggleMuteMember(roomId: String, memberPhone: String) {
        socket?.emit("toggle-mute-member", JSONObject().apply {
            put("roomId", roomId)
            put("memberPhone", memberPhone)
        })
    }

    fun sendRevokeRoomInvite(roomId: String) {
        socket?.emit("revoke-room-invite", JSONObject().apply { put("roomId", roomId) })
    }

    fun sendHandleJoinRequest(roomId: String, targetPhone: String, approve: Boolean) {
        socket?.emit("handle-join-request", JSONObject().apply {
            put("roomId", roomId)
            put("targetPhone", targetPhone)
            put("approve", approve)
        })
    }

    fun sendPinRoomMessage(roomId: String, messageId: String?) {
        socket?.emit("pin-room-message", JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId ?: JSONObject.NULL)
        })
    }

    fun sendDeleteRoomMessage(roomId: String, messageId: String) {
        socket?.emit("delete-room-message", JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId)
        })
    }

    fun sendReactRoomMessage(roomId: String, messageId: String, emoji: String) {
        socket?.emit("react-room-message", JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId)
            put("emoji", emoji)
        })
    }

    fun sendAddRoomComment(roomId: String, messageId: String, text: String) {
        socket?.emit("add-room-comment", JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId)
            put("text", text)
        })
    }

    fun sendLeaveRoom(roomId: String) {
        socket?.emit("leave-room", JSONObject().apply { put("roomId", roomId) })
    }

    fun sendShareRoomKey(roomId: String, targetUserId: String, encryptedKey: String) {
        socket?.emit("share-room-key", JSONObject().apply {
            put("roomId", roomId)
            put("targetUserId", targetUserId)
            put("encryptedKey", encryptedKey)
        })
    }

    fun sendGroupCallAdminMute(roomId: String, targetUserId: String) {
        socket?.emit("group-call-admin-mute", JSONObject().apply {
            put("roomId", roomId)
            put("targetUserId", targetUserId)
        })
    }

    fun sendGroupCallAdminKick(roomId: String, targetUserId: String) {
        socket?.emit("group-call-admin-kick", JSONObject().apply {
            put("roomId", roomId)
            put("targetUserId", targetUserId)
        })
    }

    fun sendGroupCallStageMode(roomId: String, enabled: Boolean) {
        socket?.emit("group-call-stage-mode", JSONObject().apply {
            put("roomId", roomId)
            put("enabled", enabled)
        })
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
        socket?.emit("send-room-message", JSONObject().apply {
            put("roomId", roomId)
            put("id", id)
            put("text", text)
            put("kind", kind)
            put("topicName", topicName)
            if (!mediaData.isNullOrBlank()) put("mediaData", mediaData)
            if (!fileName.isNullOrBlank()) put("fileName", fileName)
            if (!pollQuestion.isNullOrBlank()) put("pollQuestion", pollQuestion)
            if (!pollOptions.isNullOrEmpty()) put("pollOptions", JSONArray(pollOptions))
            if (quizCorrectIndex >= 0) put("quizCorrectIndex", quizCorrectIndex)
        })
    }

    fun sendJoinGroupCall(roomId: String, callType: CallType) {
        socket?.emit("join-group-call", JSONObject().apply {
            put("roomId", roomId)
            put("callType", callType.raw)
        })
    }

    fun sendLeaveGroupCall(roomId: String) {
        socket?.emit("leave-group-call", JSONObject().apply { put("roomId", roomId) })
    }

    fun sendGroupCallOffer(roomId: String, targetUserId: String, sdp: SessionDescription) {
        socket?.emit("group-call-offer", JSONObject().apply {
            put("roomId", roomId)
            put("targetUserId", targetUserId)
            put("sdp", sdp.description)
        })
    }

    fun sendGroupCallAnswer(roomId: String, targetUserId: String, sdp: SessionDescription) {
        socket?.emit("group-call-answer", JSONObject().apply {
            put("roomId", roomId)
            put("targetUserId", targetUserId)
            put("sdp", sdp.description)
        })
    }

    fun sendGroupCallIce(roomId: String, targetUserId: String, candidate: IceCandidate) {
        socket?.emit("group-call-ice", JSONObject().apply {
            put("roomId", roomId)
            put("targetUserId", targetUserId)
            put("candidate", JSONObject().apply {
                put("sdpMid", candidate.sdpMid)
                put("sdpMLineIndex", candidate.sdpMLineIndex)
                put("sdp", candidate.sdp)
            })
        })
    }

    fun sendGroupCallMediaState(roomId: String, isMuted: Boolean, isCameraOn: Boolean) {
        socket?.emit("group-call-media-state", JSONObject().apply {
            put("roomId", roomId)
            put("isMuted", isMuted)
            put("isCameraOn", isCameraOn)
        })
    }

    fun sendVotePoll(roomId: String, messageId: String, optionIndex: Int) {
        socket?.emit("vote-poll", JSONObject().apply {
            put("roomId", roomId)
            put("messageId", messageId)
            put("optionIndex", optionIndex)
        })
    }

    private fun parseRoomMessage(obj: JSONObject): RoomMessage {
        val reactionsObj = obj.optJSONObject("reactions")
        val reactionsMap = buildMap {
            if (reactionsObj != null) {
                val keys = reactionsObj.keys()
                while (keys.hasNext()) {
                    val emoji = keys.next()
                    val arr = reactionsObj.optJSONArray(emoji)
                    if (arr != null && arr.length() > 0) put(emoji, arr.length())
                }
            }
        }
        val commentsArr = obj.optJSONArray("comments")
        val commentsList = buildList {
            if (commentsArr != null) {
                for (i in 0 until commentsArr.length()) add(commentsArr.optString(i))
            }
        }
        return RoomMessage(
            id = obj.optString("id"),
            roomId = obj.optString("roomId"),
            senderPhone = obj.optString("senderPhone"),
            senderName = obj.optString("senderName"),
            text = obj.optString("text"),
            kind = MessageKind.fromRaw(obj.optString("kind", "text")),
            mediaData = obj.optString("mediaData").takeIf { it.isNotBlank() && it != "null" },
            fileName = obj.optString("fileName").takeIf { it.isNotBlank() && it != "null" },
            topicName = obj.optString("topicName", "عام").ifBlank { "عام" },
            pollQuestion = obj.optString("pollQuestion").takeIf { it.isNotBlank() && it != "null" },
            quizCorrectIndex = obj.optInt("quizCorrectIndex", -1),
            pollOptions = parsePollOptions(obj.optJSONArray("pollOptions")),
            reactions = reactionsMap,
            comments = commentsList,
            viewsCount = obj.optInt("viewsCount", 1),
            timestampMillis = obj.optLong("timestamp", System.currentTimeMillis())
        )
    }

    private fun parseStory(obj: JSONObject): StoryItem = StoryItem(
        id = obj.optString("id"),
        userId = obj.optString("userId"),
        userName = obj.optString("userName"),
        caption = obj.optString("caption"),
        imageBase64 = obj.optString("imageBase64").takeIf { it.isNotBlank() && it != "null" },
        bgColorIndex = obj.optInt("bgColorIndex", 0),
        privacy = obj.optString("privacy", "contacts"),
        durationHours = obj.optInt("durationHours", 24),
        viewersCount = obj.optInt("viewersCount", 0),
        createdAtMillis = obj.optLong("createdAt", System.currentTimeMillis()),
        expiresAtMillis = obj.optLong("expiresAt", System.currentTimeMillis() + 86_400_000L)
    )

    private fun parsePollOptions(arr: JSONArray?): List<PollOptionItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val votesArr = o.optJSONArray("votes")
                val votes = buildList {
                    if (votesArr != null) {
                        for (j in 0 until votesArr.length()) add(votesArr.optString(j))
                    }
                }
                add(PollOptionItem(id = o.optInt("id", i), label = o.optString("label"), votes = votes))
            }
        }
    }

    fun sendHealthPing() {
        socket?.emit("ping-health", JSONObject().apply {
            put("sentAt", System.currentTimeMillis())
        })
    }

    fun sendPresenceState(online: Boolean) {
        socket?.emit("client-presence-state", JSONObject().apply {
            put("online", online)
        })
    }

    fun sendRequestPresenceRefresh() {
        socket?.emit("request-presence-refresh", JSONObject())
    }

    fun sendRequestActiveSessions() {
        socket?.emit("request-active-sessions", JSONObject())
    }

    fun sendRevokeSession(sessionId: String) {
        socket?.emit("revoke-session", JSONObject().apply {
            put("sessionId", sessionId)
        })
    }

    /**
     * Sealed Sender Blind Relay emission: server NEVER receives fromUserId, fromName, kind, or message length.
     */
    fun sendSealedMessage(id: String, toUserId: String, sealedEnvelope: String, timestamp: Long) {
        socket?.emit("sealed-message", JSONObject().apply {
            put("id", id)
            put("toUserId", toUserId)
            put("sealedEnvelope", sealedEnvelope)
            put("timestamp", timestamp)
        })
    }

    fun sendMeshNearbyHashes(hashes: List<String>) {
        if (hashes.isEmpty()) return
        socket?.emit("mesh-nearby-hashes", JSONObject().apply {
            val arr = org.json.JSONArray()
            hashes.take(60).forEach { arr.put(it) }
            put("hashes", arr)
        })
    }

    fun sendMeshAckReceived(messageId: String) {
        if (messageId.isBlank()) return
        socket?.emit("mesh-ack-received", JSONObject().apply {
            put("messageId", messageId)
        })
    }

    fun requestProximityGraph(passProof: String) {
        socket?.emit("mesh-proximity-graph-request", JSONObject().apply {
            put("passProof", passProof)
        })
    }

    fun sendRegisterQrToken(token: String) {
        socket?.emit("register-qr-token", JSONObject().apply {
            put("token", token)
        })
    }

    fun sendResolveQrToken(token: String) {
        socket?.emit("resolve-qr-token", JSONObject().apply {
            put("token", token)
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

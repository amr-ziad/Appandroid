package com.example.webrtccall.service

import android.util.Log
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.CallType
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Wakes the Android app even in TERMINATED state when a high-priority
 * FCM data-only payload arrives from the signaling server.
 */
class CallFirebaseMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        when (data["type"]) {
            "INCOMING_CALL" -> {
                val callId = data["callId"].orEmpty()
                val callerId = data["callerId"].orEmpty()
                val callerName = data["callerName"] ?: callerId
                val callType = CallType.fromRaw(data["callType"])

                Log.d(TAG, "Incoming call push received in background/terminated: $callId from $callerName")

                CallNotificationManager.showIncomingCallNotification(
                    context = applicationContext,
                    callId = callId,
                    callerId = callerId,
                    callerName = callerName,
                    callType = callType
                )
            }
            "CHAT_MESSAGE" -> {
                val messageId = data["messageId"].orEmpty()
                val fromUserId = data["fromUserId"].orEmpty()
                val fromName = data["fromName"] ?: fromUserId
                val text = data["text"].orEmpty()
                val timestamp = data["timestamp"]?.toLongOrNull() ?: System.currentTimeMillis()
                if (fromUserId.isNotBlank() && text.isNotBlank()) {
                    val storage = CallStorage(applicationContext)
                    storage.addDirectMessage(
                        com.example.webrtccall.model.DirectMessage(
                            id = messageId.ifBlank { "$fromUserId-$timestamp" },
                            peerPhone = CallStorage.normalizePhone(fromUserId),
                            peerName = fromName,
                            text = text,
                            isFromMe = false,
                            timestampMillis = timestamp,
                            isDelivered = true
                        )
                    )
                    AppConnectionManager.notifyMessagesChanged()
                    CallNotificationManager.showChatMessageNotification(
                        context = applicationContext,
                        peerPhone = fromUserId,
                        peerName = fromName,
                        messageText = text
                    )
                }
            }
        }
    }

    override fun onNewToken(token: String) {
        Log.d(TAG, "New FCM token received")
        CallStorage(applicationContext).saveFcmToken(token)
        CallActionBus.dispatch(CallActionEvent.FcmTokenRefreshed(token))
    }

    companion object {
        private const val TAG = "CallFCMService"
    }
}

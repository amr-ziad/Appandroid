package com.example.webrtccall.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.example.webrtccall.R
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.MessageKind
import java.util.UUID

/**
 * Handles inline Direct Reply from chat notifications without opening the app.
 */
class DirectReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val peerPhone = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_ID).orEmpty()
        val peerName = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME).orEmpty().ifBlank { peerPhone }
        val notifId = intent.getIntExtra(CallNotificationManager.EXTRA_NOTIFICATION_ID, 2000)
        if (peerPhone.isBlank()) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (intent.action == CallNotificationManager.ACTION_MARK_READ) {
            CallStorage(context).markThreadRead(peerPhone)
            if (!peerPhone.startsWith("bt_") && !peerPhone.startsWith("offline_")) {
                AppConnectionManager.sendMessageRead(peerPhone)
            }
            AppConnectionManager.notifyMessagesChanged()
            CallNotificationManager.clearChatNotification(context, peerPhone)
            return
        }

        if (intent.action != CallNotificationManager.ACTION_DIRECT_REPLY) return
        val remoteInput = RemoteInput.getResultsFromIntent(intent) ?: return
        val replyText = remoteInput.getCharSequence(CallNotificationManager.KEY_TEXT_REPLY)?.toString()?.trim()
        if (replyText.isNullOrBlank()) return

        val storage = CallStorage(context)
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        storage.addDirectMessage(
            DirectMessage(
                id = msgId,
                peerPhone = peerPhone,
                peerName = peerName,
                text = replyText,
                isFromMe = true,
                kind = MessageKind.TEXT,
                timestampMillis = now
            )
        )
        storage.markThreadRead(peerPhone)
        AppConnectionManager.ensureConnected(context)
        AppConnectionManager.sendEncryptedDirectMessage(
            context = context,
            id = msgId,
            toUserId = peerPhone,
            plainText = replyText,
            timestamp = now,
            kind = MessageKind.TEXT
        )
        AppConnectionManager.notifyMessagesChanged()
        CallNotificationManager.clearChatNotification(context, peerPhone)

        val repliedNotification = NotificationCompat.Builder(context, CallNotificationManager.MESSAGES_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(peerName)
            .setContentText("تم إرسال ردك: $replyText")
            .setAutoCancel(true)
            .build()
        manager.notify(notifId, repliedNotification)
    }
}

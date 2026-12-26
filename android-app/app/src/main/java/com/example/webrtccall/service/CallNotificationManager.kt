package com.example.webrtccall.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import com.example.webrtccall.MainActivity
import com.example.webrtccall.R
import com.example.webrtccall.model.CallType
import com.example.webrtccall.ui.IncomingCallActivity
import java.util.concurrent.ConcurrentHashMap

object CallNotificationManager {

    const val INCOMING_CHANNEL_ID = "incoming_calls_channel"
    const val ONGOING_CHANNEL_ID = "ongoing_calls_channel"
    const val MISSED_CHANNEL_ID = "missed_calls_channel"
    const val MESSAGES_CHANNEL_ID = "chat_messages_channel"
    const val BACKGROUND_CHANNEL_ID = "background_connection_channel"
    const val INCOMING_NOTIFICATION_ID = 1001
    const val ONGOING_NOTIFICATION_ID = 1002
    const val MISSED_NOTIFICATION_ID = 1003
    const val BACKGROUND_NOTIFICATION_ID = 1004
    private const val MESSAGES_SUMMARY_ID = 1999
    private const val GROUP_KEY_MESSAGES = "com.example.webrtccall.GROUP_MESSAGES"

    private val unreadMessagesByPeer = ConcurrentHashMap<String, MutableList<Pair<String, Long>>>()
    private val peerNamesMap = ConcurrentHashMap<String, String>()
    private val missedCallsCountByPeer = ConcurrentHashMap<String, Int>()

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val incomingChannel = NotificationChannel(
            INCOMING_CHANNEL_ID,
            "المكالمات الواردة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات المكالمات الصوتية والفيديو الواردة"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600)
            setSound(ringtoneUri, audioAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val ongoingChannel = NotificationChannel(
            ONGOING_CHANNEL_ID,
            "المكالمات الجارية",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار استمرار المكالمة في الخلفية"
            setSound(null, null)
        }

        val missedChannel = NotificationChannel(
            MISSED_CHANNEL_ID,
            "المكالمات الفائتة",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات المكالمات التي لم يتم الرد عليها"
        }

        val messagesChannel = NotificationChannel(
            MESSAGES_CHANNEL_ID,
            "الرسائل والمحادثات",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات الرسائل الجديدة الواردة"
            enableVibration(true)
        }

        val backgroundChannel = NotificationChannel(
            BACKGROUND_CHANNEL_ID,
            "الخدمة في الخلفية",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "إبقاء الاتصال نشطًا لاستقبال المكالمات والرسائل عند إغلاق التطبيق"
            setSound(null, null)
            setShowBadge(false)
        }

        manager.createNotificationChannel(incomingChannel)
        manager.createNotificationChannel(ongoingChannel)
        manager.createNotificationChannel(missedChannel)
        manager.createNotificationChannel(messagesChannel)
        manager.createNotificationChannel(backgroundChannel)
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerId: String,
        callerName: String,
        callType: CallType
    ) {
        createChannels(context)

        val fullScreenIntent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_ID, callerId)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_CALL_TYPE, callType.raw)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            200,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_ACCEPT_CALL
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_ID, callerId)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_CALL_TYPE, callType.raw)
        }
        val acceptPendingIntent = PendingIntent.getActivity(
            context,
            201,
            acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rejectIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_REJECT_CALL
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_ID, callerId)
        }
        val rejectPendingIntent = PendingIntent.getBroadcast(
            context,
            202,
            rejectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerPerson = Person.Builder()
            .setName(callerName)
            .setImportant(true)
            .build()

        val callTypeLabel = if (callType == CallType.VIDEO) "مكالمة فيديو واردة" else "مكالمة صوتية واردة"

        val notification = NotificationCompat.Builder(context, INCOMING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(callerName)
            .setContentText(callTypeLabel)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    callerPerson,
                    rejectPendingIntent,
                    acceptPendingIntent
                ).setIsVideo(callType == CallType.VIDEO)
            )
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(INCOMING_NOTIFICATION_ID, notification)
    }

    fun buildOngoingCallNotification(
        context: Context,
        remoteName: String,
        callType: CallType
    ): Notification {
        createChannels(context)

        val openCallIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            300,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_END_CALL
        }
        val endPendingIntent = PendingIntent.getBroadcast(
            context,
            301,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val person = Person.Builder().setName(remoteName).build()

        return NotificationCompat.Builder(context, ONGOING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(remoteName)
            .setContentText(if (callType == CallType.VIDEO) "مكالمة فيديو جارية" else "مكالمة صوتية جارية")
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(person, endPendingIntent)
                    .setIsVideo(callType == CallType.VIDEO)
            )
            .build()
    }

    fun showMissedCallNotification(
        context: Context,
        callerId: String,
        callerName: String,
        callType: CallType
    ) {
        createChannels(context)

        val callBackIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_CALL_BACK
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALLER_ID, callerId)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_CALL_TYPE, callType.raw)
        }
        val callBackPendingIntent = PendingIntent.getActivity(
            context,
            400,
            callBackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val missedCount = (missedCallsCountByPeer[callerId] ?: 0) + 1
        missedCallsCountByPeer[callerId] = missedCount
        val baseLabel = if (callType == CallType.VIDEO) "مكالمة فيديو فائتة" else "مكالمة صوتية فائتة"
        val label = if (missedCount > 1) "$missedCount مكالمات فائتة" else baseLabel
        val notifId = MISSED_NOTIFICATION_ID + (callerId.hashCode() and 0x01FF)
        val notification = NotificationCompat.Builder(context, MISSED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(label)
            .setContentText("من $callerName")
            .setNumber(missedCount)
            .setAutoCancel(true)
            .setContentIntent(callBackPendingIntent)
            .addAction(R.drawable.ic_call_notification, "معاودة الاتصال", callBackPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notifId, notification)
    }

    fun clearMissedCallNotification(context: Context, callerId: String? = null) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (callerId.isNullOrBlank()) {
            missedCallsCountByPeer.keys.forEach { key ->
                manager.cancel(MISSED_NOTIFICATION_ID + (key.hashCode() and 0x01FF))
            }
            missedCallsCountByPeer.clear()
            manager.cancel(MISSED_NOTIFICATION_ID)
        } else {
            missedCallsCountByPeer.remove(callerId)
            manager.cancel(MISSED_NOTIFICATION_ID + (callerId.hashCode() and 0x01FF))
        }
    }

    fun buildBackgroundServiceNotification(context: Context): Notification {
        createChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            500,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, BACKGROUND_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle("متصل بأمان")
            .setContentText("جاهز لاستقبال المكالمات والرسائل في الخلفية")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun formatNotificationBody(raw: String): String = when {
        raw.startsWith("[WASL_ALBUM_V1]") -> "🖼️ ألبوم صور"
        raw.startsWith("[WASL_VIDNOTE_V1]") -> "🎥 رسالة فيديو دائرية"
        raw.startsWith("[WASL_CHECKLIST_V1]") -> "☑️ قائمة مهام"
        raw.startsWith("[WASL_CALL_CARD]") -> "📞 سجل مكالمة"
        else -> raw
    }

    fun showChatMessageNotification(
        context: Context,
        peerPhone: String,
        peerName: String,
        messageText: String,
        unreadCount: Int = 0
    ) {
        createChannels(context)
        val openChatIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CHAT
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALLER_ID, peerPhone)
            putExtra(EXTRA_CALLER_NAME, peerName)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            peerPhone.hashCode(),
            openChatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notifId = 2000 + (peerPhone.hashCode() and 0x0FFF)
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("اكتب ردًا سريعًا...")
            .build()
        val replyIntent = Intent(context, DirectReplyReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_CALLER_ID, peerPhone)
            putExtra(EXTRA_CALLER_NAME, peerName)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 10000,
            replyIntent,
            replyFlags
        )
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_call_notification,
            "رد سريع",
            replyPendingIntent
        ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()

        val markReadIntent = Intent(context, DirectReplyReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CALLER_ID, peerPhone)
            putExtra(EXTRA_CALLER_NAME, peerName)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 20000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            R.drawable.ic_call_notification,
            "تمت القراءة",
            markReadPendingIntent
        ).build()

        val storage = com.example.webrtccall.data.CallStorage(context)
        val hidePreview = storage.isHideNotificationPreview()
        val resolvedPeerName = peerName.ifBlank { peerPhone }
        peerNamesMap[peerPhone] = resolvedPeerName

        val cleanText = formatNotificationBody(messageText)
        val history = unreadMessagesByPeer.getOrPut(peerPhone) { mutableListOf() }
        synchronized(history) {
            history.add(cleanText to System.currentTimeMillis())
            if (history.size > 8) history.removeAt(0)
        }

        val storageUnread = runCatching {
            storage.buildChatThreads(emptySet(), emptyMap(), emptyMap(), emptySet(), emptyMap())
                .firstOrNull { com.example.webrtccall.data.CallStorage.phonesMatch(it.peerPhone, peerPhone) }
                ?.unreadCount ?: 0
        }.getOrDefault(0)
        val effectiveCount = maxOf(unreadCount, storageUnread, history.size)

        val countBadgeText = when {
            effectiveCount <= 1 -> ""
            effectiveCount == 2 -> " (رسالتان)"
            effectiveCount in 3..10 -> " ($effectiveCount رسائل)"
            else -> " ($effectiveCount رسالة)"
        }

        val displayTitle = if (hidePreview) "وَصل" else "$resolvedPeerName$countBadgeText"
        val displayBody = if (hidePreview) {
            if (effectiveCount > 1) "لديك $effectiveCount رسائل جديدة" else "لديك رسالة جديدة"
        } else {
            cleanText
        }

        val builder = NotificationCompat.Builder(context, MESSAGES_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setSubText(if (effectiveCount > 1 && !hidePreview) "$effectiveCount غير مقروءة" else null)
            .setNumber(effectiveCount)
            .setGroup(GROUP_KEY_MESSAGES)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(if (hidePreview) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!hidePreview) {
            val mePerson = Person.Builder().setName("أنت").build()
            val senderPerson = Person.Builder()
                .setKey(peerPhone)
                .setName(resolvedPeerName)
                .build()
            val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
                .setConversationTitle(if (effectiveCount > 1) "$resolvedPeerName$countBadgeText" else null)
            synchronized(history) {
                history.forEach { (msg, ts) ->
                    messagingStyle.addMessage(msg, ts, senderPerson)
                }
            }
            builder.setStyle(messagingStyle)
            builder.addAction(replyAction)
            builder.addAction(markReadAction)
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notifId, builder.build())
        updateMessagesSummaryNotification(context, hidePreview)
    }

    private fun updateMessagesSummaryNotification(context: Context, hidePreview: Boolean) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val activePeers = unreadMessagesByPeer.entries.filter { it.value.isNotEmpty() }
        if (activePeers.size < 2) {
            manager.cancel(MESSAGES_SUMMARY_ID)
            return
        }
        val totalUnread = activePeers.sumOf { it.value.size }
        val openHomeIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            MESSAGES_SUMMARY_ID,
            openHomeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("$totalUnread رسائل جديدة من ${activePeers.size} محادثات")
            .setSummaryText("وَصل")
        if (!hidePreview) {
            activePeers.take(5).forEach { (phone, msgs) ->
                val name = peerNamesMap[phone] ?: phone
                val last = msgs.lastOrNull()?.first.orEmpty()
                val suffix = if (msgs.size > 1) " (${msgs.size})" else ""
                inboxStyle.addLine("$name$suffix: $last")
            }
        }
        val summary = NotificationCompat.Builder(context, MESSAGES_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle("وَصل")
            .setContentText("$totalUnread رسائل جديدة من ${activePeers.size} محادثات")
            .setStyle(inboxStyle)
            .setNumber(totalUnread)
            .setGroup(GROUP_KEY_MESSAGES)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        manager.notify(MESSAGES_SUMMARY_ID, summary)
    }

    fun clearChatNotification(context: Context, peerPhone: String) {
        unreadMessagesByPeer.remove(peerPhone)
        peerNamesMap.remove(peerPhone)
        val notifId = 2000 + (peerPhone.hashCode() and 0x0FFF)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(notifId)
        val hidePreview = runCatching {
            com.example.webrtccall.data.CallStorage(context).isHideNotificationPreview()
        }.getOrDefault(false)
        updateMessagesSummaryNotification(context, hidePreview)
    }

    fun cancelIncomingNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(INCOMING_NOTIFICATION_ID)
    }

    const val ACTION_ACCEPT_CALL = "com.example.webrtccall.ACTION_ACCEPT_CALL"
    const val ACTION_REJECT_CALL = "com.example.webrtccall.ACTION_REJECT_CALL"
    const val ACTION_END_CALL = "com.example.webrtccall.ACTION_END_CALL"
    const val ACTION_CALL_BACK = "com.example.webrtccall.ACTION_CALL_BACK"
    const val ACTION_OPEN_CHAT = "com.example.webrtccall.ACTION_OPEN_CHAT"
    const val ACTION_DIRECT_REPLY = "com.example.webrtccall.ACTION_DIRECT_REPLY"
    const val ACTION_MARK_READ = "com.example.webrtccall.ACTION_MARK_READ"

    const val KEY_TEXT_REPLY = "key_text_reply"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_CALL_ID = "extra_call_id"
    const val EXTRA_CALLER_ID = "extra_caller_id"
    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val EXTRA_CALL_TYPE = "extra_call_type"
}

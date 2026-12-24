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

        val label = if (callType == CallType.VIDEO) "مكالمة فيديو فائتة" else "مكالمة صوتية فائتة"
        val notification = NotificationCompat.Builder(context, MISSED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(label)
            .setContentText("من $callerName")
            .setAutoCancel(true)
            .setContentIntent(callBackPendingIntent)
            .addAction(R.drawable.ic_call_notification, "معاودة الاتصال", callBackPendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(MISSED_NOTIFICATION_ID, notification)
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

    fun showChatMessageNotification(
        context: Context,
        peerPhone: String,
        peerName: String,
        messageText: String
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

        val hidePreview = com.example.webrtccall.data.CallStorage(context).isHideNotificationPreview()
        val displayTitle = if (hidePreview) "وَصل" else peerName.ifBlank { peerPhone }
        val displayBody = if (hidePreview) "لديك رسالة جديدة" else messageText

        val builder = NotificationCompat.Builder(context, MESSAGES_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(if (hidePreview) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        if (!hidePreview) {
            builder.addAction(replyAction)
            builder.addAction(markReadAction)
        }
        val notification = builder.build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(notifId, notification)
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

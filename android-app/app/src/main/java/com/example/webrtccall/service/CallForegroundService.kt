package com.example.webrtccall.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.webrtccall.model.CallType

class CallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val remoteName = intent?.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME) ?: "مكالمة جارية"
        val callType = CallType.fromRaw(intent?.getStringExtra(CallNotificationManager.EXTRA_CALL_TYPE))

        val notification = CallNotificationManager.buildOngoingCallNotification(
            context = this,
            remoteName = remoteName,
            callType = callType
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val isScreenShare = intent?.getBooleanExtra(EXTRA_SCREEN_SHARE, false) == true
            val serviceType = when {
                isScreenShare -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                callType == CallType.VIDEO -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(CallNotificationManager.ONGOING_NOTIFICATION_ID, notification, serviceType)
        } else {
            startForeground(CallNotificationManager.ONGOING_NOTIFICATION_ID, notification)
        }

        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_SCREEN_SHARE = "extra_screen_share"

        fun start(context: Context, remoteName: String, callType: CallType, screenShare: Boolean = false) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(CallNotificationManager.EXTRA_CALLER_NAME, remoteName)
                putExtra(CallNotificationManager.EXTRA_CALL_TYPE, callType.raw)
                putExtra(EXTRA_SCREEN_SHARE, screenShare)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CallForegroundService::class.java))
        }
    }
}

package com.example.webrtccall.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.webrtccall.data.CallStorage

/**
 * Persistent START_STICKY foreground service that keeps the Socket.IO connection
 * alive in the background so incoming calls ring and messages arrive even after
 * the user closes or swipes the app away.
 */
class CallBackgroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val storage = CallStorage(applicationContext)
        if (!storage.isLoggedIn()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = CallNotificationManager.buildBackgroundServiceNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                CallNotificationManager.BACKGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(CallNotificationManager.BACKGROUND_NOTIFICATION_ID, notification)
        }

        isRunning = true
        AppConnectionManager.ensureConnected(applicationContext)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, CallBackgroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            isRunning = false
            context.stopService(Intent(context, CallBackgroundService::class.java))
        }
    }
}

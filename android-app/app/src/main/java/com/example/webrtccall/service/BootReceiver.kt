package com.example.webrtccall.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.webrtccall.data.CallStorage

/**
 * Automatically restarts the background signaling service after device reboot
 * if the user is signed in.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            if (CallStorage(context.applicationContext).isLoggedIn()) {
                CallBackgroundService.start(context.applicationContext)
            }
        }
    }
}

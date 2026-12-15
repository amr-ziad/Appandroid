package com.example.webrtccall.service

import android.annotation.SuppressLint
import android.content.Context
import android.os.PowerManager
import android.util.Log

/**
 * Turns off the display automatically when the user holds the phone to their ear
 * during an earpiece voice call, preventing accidental screen touches.
 */
class CallProximityManager(context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    @SuppressLint("WakelockTimeout")
    fun setEnabled(enabled: Boolean) {
        if (enabled) {
            if (wakeLock?.isHeld == true) return
            if (!powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
            runCatching {
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                    "WebRtcCall:ProximityLock"
                ).apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.onFailure {
                Log.w(TAG, "Failed to acquire proximity wake lock", it)
            }
        } else {
            release()
        }
    }

    fun release() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    companion object {
        private const val TAG = "CallProximityManager"
    }
}

package com.example.webrtccall.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.webrtccall.data.CallStorage
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallNotificationManager.ACTION_REJECT_CALL -> {
                CallNotificationManager.cancelIncomingNotification(context)
                val callId = intent.getStringExtra(CallNotificationManager.EXTRA_CALL_ID).orEmpty()
                val callerId = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_ID).orEmpty()

                val handled = CallActionBus.dispatch(
                    CallActionEvent.Reject(callId = callId, callerId = callerId)
                )

                // If app was in terminated state (no active ViewModel listener), notify server over HTTP
                if (!handled && callId.isNotEmpty() && callerId.isNotEmpty()) {
                    val pendingResult = goAsync()
                    val storage = CallStorage(context.applicationContext)
                    val serverUrl = storage.getServerUrl().trimEnd('/')
                    val calleeId = storage.getUserId()

                    Thread {
                        try {
                            val conn = (URL("$serverUrl/api/calls/reject").openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                connectTimeout = 5000
                                readTimeout = 5000
                                doOutput = true
                                setRequestProperty("Content-Type", "application/json")
                            }
                            val body = JSONObject().apply {
                                put("callId", callId)
                                put("callerId", callerId)
                                put("calleeId", calleeId)
                                put("reason", "declined")
                            }.toString()
                            conn.outputStream.use { it.write(body.toByteArray()) }
                            conn.responseCode
                            conn.disconnect()
                        } catch (e: Exception) {
                            Log.w("CallActionReceiver", "HTTP reject fallback failed", e)
                        } finally {
                            pendingResult.finish()
                        }
                    }.start()
                }
            }
            CallNotificationManager.ACTION_END_CALL -> {
                CallForegroundService.stop(context)
                CallActionBus.dispatch(CallActionEvent.EndCall)
            }
        }
    }
}

sealed class CallActionEvent {
    data class Reject(val callId: String, val callerId: String) : CallActionEvent()
    data object EndCall : CallActionEvent()
    data class FcmTokenRefreshed(val token: String) : CallActionEvent()
}

object CallActionBus {
    private var listener: ((CallActionEvent) -> Unit)? = null

    fun setListener(l: ((CallActionEvent) -> Unit)?) {
        listener = l
    }

    fun dispatch(event: CallActionEvent): Boolean {
        val current = listener ?: return false
        current.invoke(event)
        return true
    }
}

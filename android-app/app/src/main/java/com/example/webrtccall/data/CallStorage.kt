package com.example.webrtccall.data

import android.content.Context
import com.example.webrtccall.BuildConfig
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import org.json.JSONArray
import org.json.JSONObject

class CallStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSession(userId: String, userName: String, serverUrl: String) {
        prefs.edit()
            .putString(KEY_USER_ID, userId)
            .putString(KEY_USER_NAME, userName)
            .putString(KEY_SERVER_URL, serverUrl)
            .apply()
    }

    fun getUserId(): String = prefs.getString(KEY_USER_ID, "").orEmpty()

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "").orEmpty()

    fun getServerUrl(): String {
        val saved = prefs.getString(KEY_SERVER_URL, null).orEmpty()
        return if (saved.isBlank() || saved == "http://10.0.2.2:3000") {
            BuildConfig.SIGNALING_URL
        } else {
            saved
        }
    }

    fun saveFcmToken(token: String) {
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
    }

    fun getFcmToken(): String? = prefs.getString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun loadCallHistory(): List<CallHistoryItem> {
        val raw = prefs.getString(KEY_CALL_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val direction = runCatching {
                        CallDirection.valueOf(obj.optString("direction", CallDirection.OUTGOING.name))
                    }.getOrDefault(CallDirection.OUTGOING)
                    add(
                        CallHistoryItem(
                            id = obj.optString("id"),
                            remoteUserId = obj.optString("remoteUserId"),
                            remoteUserName = obj.optString("remoteUserName"),
                            callType = CallType.fromRaw(obj.optString("callType")),
                            direction = direction,
                            durationSeconds = obj.optLong("durationSeconds", 0L),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addCallHistory(item: CallHistoryItem): List<CallHistoryItem> {
        val updated = (listOf(item) + loadCallHistory()).take(MAX_HISTORY_ITEMS)
        saveCallHistory(updated)
        return updated
    }

    fun clearCallHistory() {
        prefs.edit().remove(KEY_CALL_HISTORY).apply()
    }

    private fun saveCallHistory(items: List<CallHistoryItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("remoteUserId", item.remoteUserId)
                    put("remoteUserName", item.remoteUserName)
                    put("callType", item.callType.raw)
                    put("direction", item.direction.name)
                    put("durationSeconds", item.durationSeconds)
                    put("timestampMillis", item.timestampMillis)
                }
            )
        }
        prefs.edit().putString(KEY_CALL_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "webrtc_call_prefs"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CALL_HISTORY = "call_history"
        private const val MAX_HISTORY_ITEMS = 50
    }
}

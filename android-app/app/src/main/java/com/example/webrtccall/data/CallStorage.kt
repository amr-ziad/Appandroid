package com.example.webrtccall.data

import android.content.Context
import com.example.webrtccall.BuildConfig
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.ChatThread
import com.example.webrtccall.model.DirectMessage
import org.json.JSONArray
import org.json.JSONObject

class CallStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSession(phone: String, userName: String) {
        prefs.edit()
            .putString(KEY_USER_ID, normalizePhone(phone))
            .putString(KEY_USER_NAME, userName.trim())
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .apply()
    }

    fun isLoggedIn(): Boolean =
        prefs.getBoolean(KEY_IS_LOGGED_IN, false) && getUserId().isNotBlank()

    fun getUserId(): String = prefs.getString(KEY_USER_ID, "").orEmpty()

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "").orEmpty()

    fun getServerUrl(): String = BuildConfig.SIGNALING_URL

    fun saveFcmToken(token: String) {
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
    }

    fun getFcmToken(): String? = prefs.getString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() }

    // --- Direct Chat Messages Persistence ---

    @Synchronized
    fun loadAllMessages(): List<DirectMessage> {
        val raw = prefs.getString(KEY_DIRECT_MESSAGES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DirectMessage(
                            id = obj.optString("id"),
                            peerPhone = obj.optString("peerPhone"),
                            peerName = obj.optString("peerName"),
                            text = obj.optString("text"),
                            isFromMe = obj.optBoolean("isFromMe", false),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            isDelivered = obj.optBoolean("isDelivered", false),
                            isRead = obj.optBoolean("isRead", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun addDirectMessage(msg: DirectMessage): List<DirectMessage> {
        val current = loadAllMessages().toMutableList()
        if (current.any { it.id == msg.id }) return current
        current.add(msg)
        val trimmed = if (current.size > MAX_MESSAGES) current.takeLast(MAX_MESSAGES) else current
        saveAllMessages(trimmed)
        if (!msg.isFromMe) {
            incrementUnread(msg.peerPhone)
        }
        return trimmed
    }

    @Synchronized
    fun loadMessagesForPeer(peerPhone: String): List<DirectMessage> {
        val norm = normalizePhone(peerPhone)
        return loadAllMessages().filter { normalizePhone(it.peerPhone) == norm }
    }

    @Synchronized
    fun markMessageDelivered(messageId: String) {
        val updated = loadAllMessages().map {
            if (it.id == messageId) it.copy(isDelivered = true) else it
        }
        saveAllMessages(updated)
    }

    @Synchronized
    fun markOutgoingReadByPeer(peerPhone: String) {
        val norm = normalizePhone(peerPhone)
        val updated = loadAllMessages().map {
            if (it.isFromMe && normalizePhone(it.peerPhone) == norm) {
                it.copy(isDelivered = true, isRead = true)
            } else it
        }
        saveAllMessages(updated)
    }

    @Synchronized
    fun markThreadRead(peerPhone: String) {
        val norm = normalizePhone(peerPhone)
        val unreadMap = loadUnreadMap().toMutableMap()
        unreadMap.remove(norm)
        saveUnreadMap(unreadMap)
    }

    @Synchronized
    fun buildChatThreads(
        onlinePhones: Set<String>,
        onlineNames: Map<String, String>,
        typingPeers: Set<String>
    ): List<ChatThread> {
        val unreadMap = loadUnreadMap()
        val grouped = loadAllMessages().groupBy { normalizePhone(it.peerPhone) }
        return grouped.mapNotNull { (phone, msgs) ->
            val last = msgs.maxByOrNull { it.timestampMillis } ?: return@mapNotNull null
            val displayName = onlineNames[phone]
                ?: msgs.lastOrNull { it.peerName.isNotBlank() && it.peerName != phone }?.peerName
                ?: phone
            ChatThread(
                peerPhone = phone,
                peerName = displayName,
                lastMessage = last.text,
                lastTimestampMillis = last.timestampMillis,
                unreadCount = unreadMap[phone] ?: 0,
                isOnline = phone in onlinePhones,
                isTyping = phone in typingPeers
            )
        }.sortedByDescending { it.lastTimestampMillis }
    }

    private fun incrementUnread(peerPhone: String) {
        val norm = normalizePhone(peerPhone)
        val map = loadUnreadMap().toMutableMap()
        map[norm] = (map[norm] ?: 0) + 1
        saveUnreadMap(map)
    }

    private fun loadUnreadMap(): Map<String, Int> {
        val raw = prefs.getString(KEY_UNREAD_MAP, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optInt(k, 0))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun saveUnreadMap(map: Map<String, Int>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_UNREAD_MAP, obj.toString()).apply()
    }

    private fun saveAllMessages(messages: List<DirectMessage>) {
        val arr = JSONArray()
        messages.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("peerPhone", msg.peerPhone)
                    put("peerName", msg.peerName)
                    put("text", msg.text)
                    put("isFromMe", msg.isFromMe)
                    put("timestampMillis", msg.timestampMillis)
                    put("isDelivered", msg.isDelivered)
                    put("isRead", msg.isRead)
                }
            )
        }
        prefs.edit().putString(KEY_DIRECT_MESSAGES, arr.toString()).apply()
    }

    // --- Call History Persistence ---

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
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CALL_HISTORY = "call_history"
        private const val KEY_DIRECT_MESSAGES = "direct_messages"
        private const val KEY_UNREAD_MAP = "unread_map"
        private const val MAX_HISTORY_ITEMS = 50
        private const val MAX_MESSAGES = 500

        fun normalizePhone(raw: String): String {
            val trimmed = raw.trim()
            val hasPlus = trimmed.startsWith("+")
            val digits = trimmed.filter { it.isDigit() }
            return if (hasPlus && digits.isNotEmpty()) "+$digits" else digits
        }
    }
}

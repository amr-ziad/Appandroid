package com.example.webrtccall.data

import android.content.Context
import com.example.webrtccall.BuildConfig
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.ChatThread
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.PrivacyVisibility
import com.example.webrtccall.model.ProfilePhotoItem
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

    fun setUserName(name: String) {
        prefs.edit().putString(KEY_USER_NAME, name.trim()).apply()
    }

    fun getUsername(): String = prefs.getString(KEY_USERNAME, "").orEmpty()

    fun setUsername(username: String) {
        prefs.edit().putString(KEY_USERNAME, username.trim().removePrefix("@")).apply()
    }

    fun getBio(): String = prefs.getString(KEY_BIO, "").orEmpty()

    fun setBio(bio: String) {
        prefs.edit().putString(KEY_BIO, bio.trim()).apply()
    }

    fun loadProfilePhotos(): List<ProfilePhotoItem> {
        val raw = prefs.getString(KEY_PROFILE_PHOTOS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ProfilePhotoItem(
                            id = obj.optString("id"),
                            storedRef = obj.optString("storedRef"),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveProfilePhotos(items: List<ProfilePhotoItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("storedRef", it.storedRef)
                    put("createdAtMillis", it.createdAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_PROFILE_PHOTOS, arr.toString()).apply()
    }

    fun getActiveProfilePhotoId(): String? =
        prefs.getString(KEY_ACTIVE_PHOTO_ID, null)?.takeIf { it.isNotBlank() }

    fun setActiveProfilePhotoId(id: String?) {
        if (id.isNullOrBlank()) prefs.edit().remove(KEY_ACTIVE_PHOTO_ID).apply()
        else prefs.edit().putString(KEY_ACTIVE_PHOTO_ID, id).apply()
    }

    fun getPhotoVisibility(): PrivacyVisibility =
        PrivacyVisibility.fromRaw(prefs.getString(KEY_VIS_PHOTO, PrivacyVisibility.EVERYONE.raw))

    fun setPhotoVisibility(v: PrivacyVisibility) {
        prefs.edit().putString(KEY_VIS_PHOTO, v.raw).apply()
    }

    fun getLastSeenVisibility(): PrivacyVisibility =
        PrivacyVisibility.fromRaw(prefs.getString(KEY_VIS_LAST_SEEN, PrivacyVisibility.EVERYONE.raw))

    fun setLastSeenVisibility(v: PrivacyVisibility) {
        prefs.edit().putString(KEY_VIS_LAST_SEEN, v.raw).apply()
    }

    fun getPhoneVisibility(): PrivacyVisibility =
        PrivacyVisibility.fromRaw(prefs.getString(KEY_VIS_PHONE, PrivacyVisibility.CONTACTS.raw))

    fun setPhoneVisibility(v: PrivacyVisibility) {
        prefs.edit().putString(KEY_VIS_PHONE, v.raw).apply()
    }

    fun getCallVisibility(): PrivacyVisibility =
        PrivacyVisibility.fromRaw(prefs.getString(KEY_VIS_CALLS, PrivacyVisibility.EVERYONE.raw))

    fun setCallVisibility(v: PrivacyVisibility) {
        prefs.edit().putString(KEY_VIS_CALLS, v.raw).apply()
    }

    fun isNotificationsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun getChatFontScale(): Float = prefs.getFloat(KEY_CHAT_FONT_SCALE, 1.0f)

    fun setChatFontScale(scale: Float) {
        prefs.edit().putFloat(KEY_CHAT_FONT_SCALE, scale).apply()
    }

    fun getServerUrl(): String = BuildConfig.SIGNALING_URL

    fun saveFcmToken(token: String) {
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
    }

    fun getFcmToken(): String? = prefs.getString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() }

    // --- Theme, Privacy & Block Preferences ---

    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun getChatWallpaper(): ChatWallpaper {
        val raw = prefs.getString(KEY_CHAT_WALLPAPER, ChatWallpaper.DEFAULT.name)
        return runCatching { ChatWallpaper.valueOf(raw ?: ChatWallpaper.DEFAULT.name) }
            .getOrDefault(ChatWallpaper.DEFAULT)
    }

    fun setChatWallpaper(wallpaper: ChatWallpaper) {
        prefs.edit().putString(KEY_CHAT_WALLPAPER, wallpaper.name).apply()
    }

    fun isScreenshotBlocked(): Boolean = prefs.getBoolean(KEY_BLOCK_SCREENSHOTS, false)

    fun setScreenshotBlocked(blocked: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_SCREENSHOTS, blocked).apply()
    }

    fun getBlockedPhones(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED_PHONES, emptySet())?.toSet() ?: emptySet()

    fun blockPhone(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val updated = getBlockedPhones() + norm
        prefs.edit().putStringSet(KEY_BLOCKED_PHONES, updated).apply()
        return updated
    }

    fun unblockPhone(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val updated = getBlockedPhones() - norm
        prefs.edit().putStringSet(KEY_BLOCKED_PHONES, updated).apply()
        return updated
    }

    fun isPhoneBlocked(phone: String): Boolean {
        val blocked = getBlockedPhones()
        return blocked.any { phonesMatch(it, phone) }
    }

    fun getArchivedPhones(): Set<String> =
        prefs.getStringSet(KEY_ARCHIVED_PHONES, emptySet())?.toSet() ?: emptySet()

    fun toggleArchivePhone(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val cur = getArchivedPhones()
        val next = if (norm in cur) cur - norm else cur + norm
        prefs.edit().putStringSet(KEY_ARCHIVED_PHONES, next).apply()
        return next
    }

    fun getMutedPhones(): Set<String> =
        prefs.getStringSet(KEY_MUTED_PHONES, emptySet())?.toSet() ?: emptySet()

    fun toggleMutePhone(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val cur = getMutedPhones()
        val next = if (norm in cur) cur - norm else cur + norm
        prefs.edit().putStringSet(KEY_MUTED_PHONES, next).apply()
        return next
    }

    fun isPhoneMuted(phone: String): Boolean = normalizePhone(phone) in getMutedPhones()

    // --- Saved Contacts Book (Phonebook Sync + Manually Added Contacts) ---

    @Synchronized
    fun getSavedContactsMap(): Map<String, String> {
        val raw = prefs.getString(KEY_SAVED_CONTACTS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optString(k, k))
                }
            }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun mergeSavedContacts(entries: Map<String, String>): Map<String, String> {
        val merged = getSavedContactsMap().toMutableMap()
        entries.forEach { (rawPhone, name) ->
            val norm = normalizePhone(rawPhone)
            if (norm.length >= 7) {
                merged[norm] = name.trim().ifBlank { merged[norm] ?: norm }
            }
        }
        val obj = JSONObject()
        merged.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_SAVED_CONTACTS, obj.toString()).apply()
        return merged
    }

    @Synchronized
    fun addSavedContact(phone: String, name: String): Map<String, String> =
        mergeSavedContacts(mapOf(phone to name))

    fun getAllKnownPeerPhones(): List<String> {
        val myPhone = getUserId()
        val fromContacts = getSavedContactsMap().keys
        val fromMessages = loadAllMessages().map { normalizePhone(it.peerPhone) }
        val fromCalls = loadCallHistory().map { normalizePhone(it.remoteUserId) }
        return (fromContacts + fromMessages + fromCalls)
            .filter { it.length >= 7 && !phonesMatch(it, myPhone) }
            .distinct()
    }

    // --- Direct Chat Messages Persistence (Write-Through In-Memory Cache) ---

    @Synchronized
    fun loadAllMessages(): List<DirectMessage> {
        val now = System.currentTimeMillis()
        val cached = cachedMessages
        if (cached != null) {
            return if (cached.any { it.expiresAtMillis != null && it.expiresAtMillis <= now }) {
                val filtered = cached.filter { it.expiresAtMillis == null || it.expiresAtMillis > now }
                saveAllMessages(filtered)
                filtered
            } else {
                cached
            }
        }
        val raw = prefs.getString(KEY_DIRECT_MESSAGES, null) ?: return emptyList<DirectMessage>().also {
            cachedMessages = it
        }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expiresAt = obj.optLong("expiresAtMillis", 0L).takeIf { it > 0L }
                    if (expiresAt != null && expiresAt <= now) continue
                    add(
                        DirectMessage(
                            id = obj.optString("id"),
                            peerPhone = obj.optString("peerPhone"),
                            peerName = obj.optString("peerName"),
                            text = obj.optString("text"),
                            isFromMe = obj.optBoolean("isFromMe", false),
                            kind = MessageKind.fromRaw(obj.optString("kind", "text")),
                            replyToId = obj.optString("replyToId").takeIf { it.isNotBlank() && it != "null" },
                            replyToPreview = obj.optString("replyToPreview").takeIf { it.isNotBlank() && it != "null" },
                            isEdited = obj.optBoolean("isEdited", false),
                            reaction = obj.optString("reaction").takeIf { it.isNotBlank() && it != "null" },
                            expiresAtMillis = expiresAt,
                            durationSec = obj.optInt("durationSec", 0),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            isDelivered = obj.optBoolean("isDelivered", false),
                            isRead = obj.optBoolean("isRead", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList()).also { cachedMessages = it }
    }

    @Synchronized
    fun editDirectMessage(messageId: String, newText: String) {
        val updated = loadAllMessages().map {
            if (it.id == messageId) it.copy(text = newText, isEdited = true) else it
        }
        saveAllMessages(updated)
    }

    @Synchronized
    fun deleteDirectMessage(messageId: String) {
        val updated = loadAllMessages().filterNot { it.id == messageId }
        saveAllMessages(updated)
    }

    @Synchronized
    fun reactDirectMessage(messageId: String, emoji: String?) {
        val updated = loadAllMessages().map {
            if (it.id == messageId) it.copy(reaction = emoji?.takeIf { e -> e.isNotBlank() }) else it
        }
        saveAllMessages(updated)
    }

    fun getPinnedMessageId(peerPhone: String): String? =
        prefs.getString("$KEY_PIN_PREFIX${normalizePhone(peerPhone)}", null)?.takeIf { it.isNotBlank() }

    fun setPinnedMessageId(peerPhone: String, messageId: String?) {
        val key = "$KEY_PIN_PREFIX${normalizePhone(peerPhone)}"
        if (messageId.isNullOrBlank()) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, messageId).apply()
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
        avatarMap: Map<String, String?>,
        typingPeers: Set<String>
    ): List<ChatThread> {
        val unreadMap = loadUnreadMap()
        val grouped = loadAllMessages().groupBy { normalizePhone(it.peerPhone) }
        return grouped.mapNotNull { (phone, msgs) ->
            val last = msgs.maxByOrNull { it.timestampMillis } ?: return@mapNotNull null
            val displayName = onlineNames[phone]
                ?: msgs.lastOrNull { it.peerName.isNotBlank() && it.peerName != phone }?.peerName
                ?: phone
            val lastPreview = when (last.kind) {
                MessageKind.VOICE -> "🎤 رسالة صوتية (${last.durationSec} ث)"
                MessageKind.IMAGE -> "🖼️ صورة مشفّرة"
                MessageKind.TEXT -> last.text
            }
            val archivedSet = getArchivedPhones()
            val mutedSet = getMutedPhones()
            ChatThread(
                peerPhone = phone,
                peerName = displayName,
                avatarBase64 = avatarMap[phone],
                lastMessage = lastPreview,
                lastTimestampMillis = last.timestampMillis,
                unreadCount = unreadMap[phone] ?: 0,
                isOnline = phone in onlinePhones,
                isTyping = phone in typingPeers,
                isArchived = phone in archivedSet,
                isMuted = phone in mutedSet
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
        cachedUnreadMap?.let { return it }
        val raw = prefs.getString(KEY_UNREAD_MAP, null) ?: return emptyMap<String, Int>().also {
            cachedUnreadMap = it
        }
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, obj.optInt(k, 0))
                }
            }
        }.getOrDefault(emptyMap()).also { cachedUnreadMap = it }
    }

    private fun saveUnreadMap(map: Map<String, Int>) {
        cachedUnreadMap = map
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_UNREAD_MAP, obj.toString()).apply()
    }

    private fun saveAllMessages(messages: List<DirectMessage>) {
        cachedMessages = messages
        val arr = JSONArray()
        messages.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("peerPhone", msg.peerPhone)
                    put("peerName", msg.peerName)
                    put("text", msg.text)
                    put("isFromMe", msg.isFromMe)
                    put("kind", msg.kind.raw)
                    if (!msg.replyToId.isNullOrBlank()) put("replyToId", msg.replyToId)
                    if (!msg.replyToPreview.isNullOrBlank()) put("replyToPreview", msg.replyToPreview)
                    put("isEdited", msg.isEdited)
                    if (!msg.reaction.isNullOrBlank()) put("reaction", msg.reaction)
                    if (msg.expiresAtMillis != null) put("expiresAtMillis", msg.expiresAtMillis)
                    put("durationSec", msg.durationSec)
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
        @Volatile
        private var cachedMessages: List<DirectMessage>? = null
        @Volatile
        private var cachedUnreadMap: Map<String, Int>? = null

        private const val PREFS_NAME = "webrtc_call_prefs"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CALL_HISTORY = "call_history"
        private const val KEY_DIRECT_MESSAGES = "direct_messages"
        private const val KEY_UNREAD_MAP = "unread_map"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_CHAT_WALLPAPER = "chat_wallpaper"
        private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        private const val KEY_BLOCKED_PHONES = "blocked_phones"
        private const val KEY_ARCHIVED_PHONES = "archived_phones"
        private const val KEY_MUTED_PHONES = "muted_phones"
        private const val KEY_SAVED_CONTACTS = "saved_contacts_map"
        private const val KEY_PIN_PREFIX = "pinned_msg_"
        private const val KEY_USERNAME = "profile_username"
        private const val KEY_BIO = "profile_bio"
        private const val KEY_PROFILE_PHOTOS = "profile_photos_list"
        private const val KEY_ACTIVE_PHOTO_ID = "profile_active_photo_id"
        private const val KEY_VIS_PHOTO = "privacy_photo"
        private const val KEY_VIS_LAST_SEEN = "privacy_last_seen"
        private const val KEY_VIS_PHONE = "privacy_phone"
        private const val KEY_VIS_CALLS = "privacy_calls"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_CHAT_FONT_SCALE = "chat_font_scale"
        private const val MAX_HISTORY_ITEMS = 50
        private const val MAX_MESSAGES = 500

        fun toAsciiDigits(raw: String): String {
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                when (ch) {
                    in '0'..'9' -> sb.append(ch)
                    in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                    in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                }
            }
            return sb.toString()
        }

        fun normalizePhone(raw: String): String {
            val trimmed = raw.trim()
            val hasPlus = trimmed.startsWith("+")
            val digits = toAsciiDigits(trimmed)
            if (digits.isEmpty()) return ""
            return when {
                hasPlus -> "+$digits"
                digits.startsWith("00") && digits.length > 9 -> "+${digits.drop(2)}"
                else -> digits
            }
        }

        /**
         * Prefix-agnostic core phone key (last 9 digits after stripping country code & leading zeros).
         * Matches +970599123456, +972599123456, 0599123456, 00970599123456 as the same person!
         */
        fun phoneCoreKey(raw: String): String {
            var digits = toAsciiDigits(raw)
            if (digits.startsWith("00")) digits = digits.drop(2)
            digits = digits.trimStart('0')
            return if (digits.length > 9) digits.takeLast(9) else digits
        }

        fun phonesMatch(a: String, b: String): Boolean {
            val normA = normalizePhone(a)
            val normB = normalizePhone(b)
            if (normA.isBlank() || normB.isBlank()) return false
            if (normA == normB) return true
            val coreA = phoneCoreKey(normA)
            val coreB = phoneCoreKey(normB)
            return coreA.length >= 7 && coreA == coreB
        }

        fun findSavedContactName(phone: String, savedMap: Map<String, String>): String? {
            val norm = normalizePhone(phone)
            savedMap[norm]?.takeIf { it.isNotBlank() }?.let { return it }
            val targetCore = phoneCoreKey(norm)
            if (targetCore.length < 7) return null
            return savedMap.entries.firstOrNull { (k, v) ->
                v.isNotBlank() && phoneCoreKey(k) == targetCore
            }?.value
        }
    }
}

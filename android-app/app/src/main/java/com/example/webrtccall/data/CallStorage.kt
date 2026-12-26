package com.example.webrtccall.data

import android.content.Context
import com.example.webrtccall.BuildConfig
import com.example.webrtccall.model.AccountProfile
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CustomChatFolder
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.ChatRoom
import com.example.webrtccall.model.ChatThread
import com.example.webrtccall.model.ChatWallpaper
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.MessageKind
import com.example.webrtccall.model.PollOptionItem
import com.example.webrtccall.model.PrivacyVisibility
import com.example.webrtccall.model.ProfilePhotoItem
import com.example.webrtccall.model.RoomMessage
import com.example.webrtccall.security.DeviceCryptoManager
import com.example.webrtccall.security.EncryptedPrefsWrapper
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class CallStorage(context: Context) {

    private val appCtx = context.applicationContext
    private val prefs: android.content.SharedPreferences = EncryptedPrefsWrapper(context, PREFS_NAME)
    private val db = WaslLocalDatabase.getInstance(context)

    init {
        migrateLegacyMessagesIfNeeded()
    }

    private fun migrateLegacyMessagesIfNeeded() {
        if (prefs.getBoolean(KEY_SQLITE_MIGRATED, false)) return
        val raw = prefs.getString(KEY_DIRECT_MESSAGES, null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expiresAt = obj.optLong("expiresAtMillis", 0L).takeIf { it > 0L }
                    db.upsertMessage(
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
        }
        prefs.edit().putBoolean(KEY_SQLITE_MIGRATED, true).remove(KEY_DIRECT_MESSAGES).apply()
    }

    fun saveSession(phone: String, userName: String) {
        val norm = normalizePhone(phone)
        val cleanName = userName.trim()
        prefs.edit()
            .putString(KEY_USER_ID, norm)
            .putString(KEY_USER_NAME, cleanName)
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .apply()
        addSavedAccount(norm, cleanName.ifBlank { norm })
    }

    fun getSavedAccounts(): List<AccountProfile> {
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val p = o.optString("phone")
                    val n = o.optString("name", p)
                    if (p.isNotBlank()) add(AccountProfile(p, n))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addSavedAccount(phone: String, name: String): List<AccountProfile> {
        val norm = normalizePhone(phone)
        if (norm.isBlank()) return getSavedAccounts()
        val updated = (listOf(AccountProfile(norm, name.ifBlank { norm })) +
            getSavedAccounts().filterNot { phonesMatch(it.phone, norm) }).take(4)
        val arr = JSONArray()
        updated.forEach { acc ->
            arr.put(JSONObject().apply {
                put("phone", acc.phone)
                put("name", acc.name)
            })
        }
        prefs.edit().putString(KEY_SAVED_ACCOUNTS, arr.toString()).apply()
        return updated
    }

    fun getPinnedChats(): Set<String> =
        prefs.getStringSet(KEY_PINNED_CHATS, emptySet())?.toSet() ?: emptySet()

    fun togglePinChat(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val cur = getPinnedChats()
        val next = if (norm in cur) cur - norm else cur + norm
        prefs.edit().putStringSet(KEY_PINNED_CHATS, next).apply()
        return next
    }

    fun getHiddenVaultPhones(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_VAULT_PHONES, emptySet())?.toSet() ?: emptySet()

    fun toggleHiddenVaultChat(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val cur = getHiddenVaultPhones()
        val next = if (norm in cur) cur - norm else cur + norm
        prefs.edit().putStringSet(KEY_HIDDEN_VAULT_PHONES, next).apply()
        return next
    }

    fun getCustomFolders(): List<CustomChatFolder> {
        val raw = prefs.getString(KEY_CUSTOM_FOLDERS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pArr = o.optJSONArray("phones")
                    val phones = buildSet {
                        if (pArr != null) {
                            for (j in 0 until pArr.length()) add(pArr.optString(j))
                        }
                    }
                    add(CustomChatFolder(o.optString("id"), o.optString("name"), phones))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomFolders(folders: List<CustomChatFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("phones", JSONArray(f.peerPhones.toList()))
            })
        }
        prefs.edit().putString(KEY_CUSTOM_FOLDERS, arr.toString()).apply()
    }

    fun getQuickReplies(): List<String> {
        val raw = prefs.getString(KEY_QUICK_REPLIES, null) ?: return DEFAULT_QUICK_REPLIES
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }.ifEmpty { DEFAULT_QUICK_REPLIES }
        }.getOrDefault(DEFAULT_QUICK_REPLIES)
    }

    fun saveQuickReplies(items: List<String>) {
        prefs.edit().putString(KEY_QUICK_REPLIES, JSONArray(items.take(15)).toString()).apply()
    }

    fun getChatDraft(peerPhone: String): String =
        prefs.getString("$KEY_DRAFT_PREFIX${normalizePhone(peerPhone)}", "").orEmpty()

    fun setChatDraft(peerPhone: String, text: String) {
        val key = "$KEY_DRAFT_PREFIX${normalizePhone(peerPhone)}"
        if (text.isBlank()) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, text.take(1000)).apply()
    }

    fun getBubbleCornerDp(): Int = prefs.getInt(KEY_BUBBLE_CORNER_DP, 16)
    fun setBubbleCornerDp(dp: Int) { prefs.edit().putInt(KEY_BUBBLE_CORNER_DP, dp.coerceIn(8, 24)).apply() }

    fun getAutoLockMinutes(): Int = prefs.getInt(KEY_AUTO_LOCK_MINUTES, 0)
    fun setAutoLockMinutes(mins: Int) { prefs.edit().putInt(KEY_AUTO_LOCK_MINUTES, mins.coerceAtLeast(0)).apply() }

    fun getAutoCacheCleanDays(): Int = prefs.getInt(KEY_AUTO_CACHE_DAYS, 7)
    fun setAutoCacheCleanDays(days: Int) { prefs.edit().putInt(KEY_AUTO_CACHE_DAYS, days.coerceAtLeast(1)).apply() }

    fun isPowerSavingMode(): Boolean = prefs.getBoolean(KEY_POWER_SAVING, false)
    fun setPowerSavingMode(enabled: Boolean) { prefs.edit().putBoolean(KEY_POWER_SAVING, enabled).apply() }

    fun getPrivacyAllowExceptions(): Set<String> =
        prefs.getStringSet(KEY_PRIVACY_ALLOW_EX, emptySet())?.toSet() ?: emptySet()

    fun getPrivacyDenyExceptions(): Set<String> =
        prefs.getStringSet(KEY_PRIVACY_DENY_EX, emptySet())?.toSet() ?: emptySet()

    fun addPrivacyException(phone: String, allow: Boolean): Set<String> {
        val norm = normalizePhone(phone)
        val key = if (allow) KEY_PRIVACY_ALLOW_EX else KEY_PRIVACY_DENY_EX
        val cur = prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()
        val next = cur + norm
        prefs.edit().putStringSet(key, next).apply()
        return next
    }

    fun removePrivacyException(phone: String, allow: Boolean): Set<String> {
        val norm = normalizePhone(phone)
        val key = if (allow) KEY_PRIVACY_ALLOW_EX else KEY_PRIVACY_DENY_EX
        val cur = prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()
        val next = cur - norm
        prefs.edit().putStringSet(key, next).apply()
        return next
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

    @Synchronized
    fun renameSavedContact(phone: String, newName: String): Map<String, String> {
        val clean = newName.trim()
        if (clean.isEmpty()) return getSavedContactsMap()
        val cur = getSavedContactsMap().toMutableMap()
        val existingKey = cur.keys.firstOrNull { phonesMatch(it, phone) } ?: normalizePhone(phone)
        cur[existingKey] = clean
        val obj = JSONObject()
        cur.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_SAVED_CONTACTS, obj.toString()).apply()
        return cur
    }

    @Synchronized
    fun deleteSavedContact(phone: String): Map<String, String> {
        val cur = getSavedContactsMap().toMutableMap()
        val toRemove = cur.keys.filter { phonesMatch(it, phone) }
        toRemove.forEach { cur.remove(it) }
        val obj = JSONObject()
        cur.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_SAVED_CONTACTS, obj.toString()).apply()
        return cur
    }

    fun getFavoriteContacts(): Set<String> =
        prefs.getStringSet(KEY_FAVORITE_CONTACTS, emptySet())?.toSet() ?: emptySet()

    fun toggleFavoriteContact(phone: String): Set<String> {
        val norm = normalizePhone(phone)
        val cur = getFavoriteContacts()
        val match = cur.firstOrNull { phonesMatch(it, norm) }
        val next = if (match != null) cur - match else cur + norm
        prefs.edit().putStringSet(KEY_FAVORITE_CONTACTS, next).apply()
        return next
    }

    fun getAllKnownPeerPhones(): List<String> {
        val myPhone = getUserId()
        val fromContacts = getSavedContactsMap().keys
        val fromMessages = loadAllMessages().map { normalizePhone(it.peerPhone) }
        val fromCalls = loadCallHistory().map { normalizePhone(it.remoteUserId) }
        return (fromContacts + fromMessages + fromCalls)
            .filter { it.length >= 7 && !phonesMatch(it, myPhone) }
            .distinct()
    }

    // --- Direct Chat Messages Persistence (Indexed SQLite WaslLocalDatabase) ---

    @Synchronized
    fun loadAllMessages(): List<DirectMessage> = db.loadAllMessages()

    @Synchronized
    fun editDirectMessage(messageId: String, newText: String) {
        db.editMessage(messageId, newText)
        peerMessageCache.clear()
    }

    @Synchronized
    fun deleteDirectMessage(messageId: String) {
        db.deleteMessage(messageId)
        peerMessageCache.clear()
    }

    fun mergeLocalOfflineThreadIntoPhone(oldLocalKey: String, realPhone: String, displayName: String) {
        val normPhone = normalizePhone(realPhone)
        if (oldLocalKey.isBlank() || normPhone.isBlank() || oldLocalKey == normPhone) return
        db.mergePeerThread(oldLocalKey, normPhone, displayName)
        peerMessageCache.remove(normalizePhone(oldLocalKey))
        peerMessageCache.remove(normPhone)
    }

    @Synchronized
    fun clearMessagesForPeer(peerPhone: String) {
        db.clearMessagesForPeer(peerPhone)
        peerMessageCache.remove(normalizePhone(peerPhone))
    }

    @Synchronized
    fun reactDirectMessage(messageId: String, emoji: String?) {
        db.reactMessage(messageId, emoji.orEmpty())
        peerMessageCache.clear()
    }

    @Synchronized
    fun toggleStarDirectMessage(messageId: String) {
        db.toggleStarMessage(messageId)
        peerMessageCache.clear()
    }

    @Synchronized
    fun loadStarredMessages(): List<DirectMessage> = db.loadStarredMessages()

    @Synchronized
    fun searchAllMessages(query: String): List<DirectMessage> = db.searchMessages(query)

    fun getPinnedMessageId(peerPhone: String): String? =
        prefs.getString("$KEY_PIN_PREFIX${normalizePhone(peerPhone)}", null)?.takeIf { it.isNotBlank() }

    fun setPinnedMessageId(peerPhone: String, messageId: String?) {
        val key = "$KEY_PIN_PREFIX${normalizePhone(peerPhone)}"
        if (messageId.isNullOrBlank()) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, messageId).apply()
    }

    fun getCachedMessagesForPeer(peerPhone: String): List<DirectMessage> {
        val norm = normalizePhone(peerPhone)
        return peerMessageCache[norm].orEmpty()
    }

    @Synchronized
    fun insertDirectMessageFast(msg: DirectMessage) {
        db.upsertMessage(msg)
        if (!msg.isFromMe) {
            incrementUnread(msg.peerPhone)
        }
        val norm = normalizePhone(msg.peerPhone)
        val existing = peerMessageCache[norm]
        if (existing != null) {
            val updated = (existing.filterNot { it.id == msg.id } + msg).takeLast(80)
            peerMessageCache[norm] = updated
        }
    }

    @Synchronized
    fun addDirectMessage(msg: DirectMessage): List<DirectMessage> {
        insertDirectMessageFast(msg)
        val norm = normalizePhone(msg.peerPhone)
        return peerMessageCache[norm] ?: db.loadMessagesForPeer(msg.peerPhone).also {
            peerMessageCache[norm] = it.takeLast(80)
        }
    }

    @Synchronized
    fun loadMessagesForPeer(peerPhone: String): List<DirectMessage> {
        val norm = normalizePhone(peerPhone)
        return db.loadMessagesForPeer(peerPhone).also {
            peerMessageCache[norm] = it.takeLast(80)
        }
    }

    @Synchronized
    fun markMessageDelivered(messageId: String) {
        db.markMessageDelivered(messageId)
        peerMessageCache.forEach { (k, list) ->
            if (list.any { it.id == messageId }) {
                peerMessageCache[k] = list.map { if (it.id == messageId) it.copy(isDelivered = true) else it }
            }
        }
    }

    @Synchronized
    fun markOutgoingReadByPeer(peerPhone: String) {
        db.markPeerMessagesRead(peerPhone)
        val norm = normalizePhone(peerPhone)
        peerMessageCache[norm]?.let { list ->
            peerMessageCache[norm] = list.map { if (it.isFromMe) it.copy(isDelivered = true, isRead = true) else it }
        }
    }

    @Synchronized
    fun markThreadRead(peerPhone: String) {
        val norm = normalizePhone(peerPhone)
        val unreadMap = loadUnreadMap().toMutableMap()
        val keysToRemove = unreadMap.keys.filter { it == norm || phonesMatch(it, norm) }
        keysToRemove.forEach { unreadMap.remove(it) }
        saveUnreadMap(unreadMap)
    }

    fun getLastSeenCallsTabMillis(): Long = prefs.getLong("last_seen_calls_tab_ms", 0L)

    fun setLastSeenCallsTabMillis(ts: Long) {
        prefs.edit().putLong("last_seen_calls_tab_ms", ts).apply()
    }

    fun isHideNotificationPreview(): Boolean = prefs.getBoolean("hide_notification_preview", false)

    fun setHideNotificationPreview(hide: Boolean) {
        prefs.edit().putBoolean("hide_notification_preview", hide).apply()
    }

    fun isWipeOnFailedPin(): Boolean = prefs.getBoolean("wipe_on_failed_pin", false)

    fun setWipeOnFailedPin(enabled: Boolean) {
        prefs.edit().putBoolean("wipe_on_failed_pin", enabled).apply()
    }

    /**
     * Silently wipes Secret Vault chats and sensitive local vault metadata (triggered by Duress PIN or 10 failed PINs).
     */
    @Synchronized
    fun wipeSecretVaultAndSensitiveData() {
        val vaultPhones = getHiddenVaultPhones()
        vaultPhones.forEach { ph ->
            db.clearMessagesForPeer(ph)
        }
        prefs.edit().remove("hidden_vault_phones").apply()
    }

    // --- Encrypted Local Rooms Persistence (Offline-First + Survives Server Restarts) ---

    fun getExplicitlyLeftRoomIds(): Set<String> =
        prefs.getStringSet("explicitly_left_rooms", emptySet())?.toSet() ?: emptySet()

    fun markRoomExplicitlyLeft(roomId: String) {
        val next = getExplicitlyLeftRoomIds() + roomId
        prefs.edit().putStringSet("explicitly_left_rooms", next).apply()
    }

    @Synchronized
    fun saveRooms(rooms: List<ChatRoom>) {
        runCatching {
            val arr = JSONArray()
            rooms.forEach { r ->
                arr.put(JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("description", r.description)
                    put("isChannel", r.isChannel)
                    put("ownerPhone", r.ownerPhone)
                    put("admins", JSONArray(r.admins))
                    put("members", JSONArray(r.members))
                    put("mutedMembers", JSONArray(r.mutedMembers))
                    put("pendingRequests", JSONArray(r.pendingRequests))
                    put("memberCount", r.memberCount)
                    put("slowModeSeconds", r.slowModeSeconds)
                    put("protectContent", r.protectContent)
                    put("allowMemberMedia", r.allowMemberMedia)
                    put("allowMemberPolls", r.allowMemberPolls)
                    put("signChannelMessages", r.signChannelMessages)
                    put("requireJoinApproval", r.requireJoinApproval)
                    if (!r.pinnedMessageId.isNullOrBlank()) put("pinnedMessageId", r.pinnedMessageId)
                    put("recentActions", JSONArray(r.recentActions.take(25)))
                    put("inviteCode", r.inviteCode)
                    put("topics", JSONArray(r.topics))
                    val msgsArr = JSONArray()
                    r.messages.takeLast(120).forEach { m ->
                        msgsArr.put(JSONObject().apply {
                            put("id", m.id)
                            put("roomId", m.roomId)
                            put("senderPhone", m.senderPhone)
                            put("senderName", m.senderName)
                            put("text", m.text)
                            put("kind", m.kind.raw)
                            if (!m.mediaData.isNullOrBlank()) put("mediaData", m.mediaData)
                            if (!m.fileName.isNullOrBlank()) put("fileName", m.fileName)
                            put("topicName", m.topicName)
                            if (!m.pollQuestion.isNullOrBlank()) put("pollQuestion", m.pollQuestion)
                            put("quizCorrectIndex", m.quizCorrectIndex)
                            val optsArr = JSONArray()
                            m.pollOptions.forEach { opt ->
                                optsArr.put(JSONObject().apply {
                                    put("id", opt.id)
                                    put("label", opt.label)
                                    put("votes", JSONArray(opt.votes))
                                })
                            }
                            put("pollOptions", optsArr)
                            put("reactions", JSONObject(m.reactions))
                            put("comments", JSONArray(m.comments))
                            put("viewsCount", m.viewsCount)
                            put("timestampMillis", m.timestampMillis)
                        })
                    }
                    put("messages", msgsArr)
                })
            }
            val crypto = DeviceCryptoManager(appCtx)
            val encrypted = crypto.encryptLocalBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(appCtx.filesDir, "wasl_rooms_cache.enc").writeBytes(encrypted)
        }
    }

    @Synchronized
    fun loadRooms(): List<ChatRoom> {
        val file = File(appCtx.filesDir, "wasl_rooms_cache.enc")
        if (!file.exists()) return emptyList()
        return runCatching {
            val crypto = DeviceCryptoManager(appCtx)
            val plain = String(crypto.decryptLocalBytes(file.readBytes()), Charsets.UTF_8)
            val arr = JSONArray(plain)
            val leftIds = getExplicitlyLeftRoomIds()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank() || id in leftIds) continue
                    fun strList(key: String): List<String> {
                        val ja = o.optJSONArray(key) ?: return emptyList()
                        return (0 until ja.length()).mapNotNull { ja.optString(it).takeIf { s -> s.isNotBlank() } }
                    }
                    val msgsArr = o.optJSONArray("messages")
                    val msgs = buildList {
                        if (msgsArr != null) {
                            for (j in 0 until msgsArr.length()) {
                                val mo = msgsArr.optJSONObject(j) ?: continue
                                val optsArr = mo.optJSONArray("pollOptions")
                                val opts = buildList {
                                    if (optsArr != null) {
                                        for (k in 0 until optsArr.length()) {
                                            val oo = optsArr.optJSONObject(k) ?: continue
                                            val vArr = oo.optJSONArray("votes")
                                            val votes = if (vArr != null) (0 until vArr.length()).map { vArr.optString(it) } else emptyList()
                                            add(PollOptionItem(oo.optInt("id", k), oo.optString("label"), votes))
                                        }
                                    }
                                }
                                val rObj = mo.optJSONObject("reactions")
                                val reactions = buildMap {
                                    if (rObj != null) {
                                        val keys = rObj.keys()
                                        while (keys.hasNext()) {
                                            val k = keys.next()
                                            put(k, rObj.optInt(k, 1))
                                        }
                                    }
                                }
                                val cArr = mo.optJSONArray("comments")
                                val comments = if (cArr != null) (0 until cArr.length()).map { cArr.optString(it) } else emptyList()
                                add(
                                    RoomMessage(
                                        id = mo.optString("id"),
                                        roomId = mo.optString("roomId", id),
                                        senderPhone = mo.optString("senderPhone"),
                                        senderName = mo.optString("senderName"),
                                        text = mo.optString("text"),
                                        kind = MessageKind.fromRaw(mo.optString("kind", "text")),
                                        mediaData = mo.optString("mediaData").takeIf { it.isNotBlank() && it != "null" },
                                        fileName = mo.optString("fileName").takeIf { it.isNotBlank() && it != "null" },
                                        topicName = mo.optString("topicName", "عام"),
                                        pollQuestion = mo.optString("pollQuestion").takeIf { it.isNotBlank() && it != "null" },
                                        quizCorrectIndex = mo.optInt("quizCorrectIndex", -1),
                                        pollOptions = opts,
                                        reactions = reactions,
                                        comments = comments,
                                        viewsCount = mo.optInt("viewsCount", 1),
                                        timestampMillis = mo.optLong("timestampMillis", System.currentTimeMillis())
                                    )
                                )
                            }
                        }
                    }
                    val members = strList("members")
                    add(
                        ChatRoom(
                            id = id,
                            name = o.optString("name"),
                            description = o.optString("description"),
                            isChannel = o.optBoolean("isChannel", false),
                            ownerPhone = o.optString("ownerPhone"),
                            admins = strList("admins"),
                            members = members,
                            mutedMembers = strList("mutedMembers"),
                            pendingRequests = strList("pendingRequests"),
                            memberCount = o.optInt("memberCount", members.size.coerceAtLeast(1)),
                            slowModeSeconds = o.optInt("slowModeSeconds", 0),
                            protectContent = o.optBoolean("protectContent", false),
                            allowMemberMedia = o.optBoolean("allowMemberMedia", true),
                            allowMemberPolls = o.optBoolean("allowMemberPolls", true),
                            signChannelMessages = o.optBoolean("signChannelMessages", true),
                            requireJoinApproval = o.optBoolean("requireJoinApproval", false),
                            pinnedMessageId = o.optString("pinnedMessageId").takeIf { it.isNotBlank() && it != "null" },
                            recentActions = strList("recentActions"),
                            inviteCode = o.optString("inviteCode"),
                            topics = strList("topics").ifEmpty { listOf("عام") },
                            messages = msgs
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun buildChatThreads(
        onlinePhones: Set<String>,
        onlineNames: Map<String, String>,
        avatarMap: Map<String, String?>,
        typingPeers: Set<String>,
        lastSeenMap: Map<String, Long> = emptyMap()
    ): List<ChatThread> {
        val unreadMap = loadUnreadMap()
        val archivedSet = getArchivedPhones()
        val mutedSet = getMutedPhones()
        val pinnedSet = getPinnedChats()
        val vaultSet = getHiddenVaultPhones()
        val latestPerPeer = db.loadLatestMessagePerPeer()
        return latestPerPeer.mapNotNull { last ->
            val phone = normalizePhone(last.peerPhone)
            if (phone.isBlank()) return@mapNotNull null
            val displayName = onlineNames[phone]
                ?: last.peerName.takeIf { it.isNotBlank() && it != phone }
                ?: phone
            val lastPreview = when (last.kind) {
                MessageKind.VOICE -> "🎤 رسالة صوتية (${last.durationSec} ث)"
                MessageKind.IMAGE -> "🖼️ صورة"
                MessageKind.VIDEO -> "🎬 فيديو"
                MessageKind.FILE -> "📎 ملف"
                MessageKind.LOCATION -> "📍 موقع جغرافي"
                MessageKind.CONTACT -> "👤 جهة اتصال"
                MessageKind.TEXT -> when {
                    last.text.startsWith("[WASL_CHECKLIST_V1]|") -> "☑️ قائمة مهام تفاعلية"
                    last.text.startsWith("[WASL_ALBUM_V1]|") -> "🖼️ ألبوم صور"
                    last.text.startsWith("[WASL_VIDNOTE_V1]|") -> "🎥 رسالة فيديو دائرية"
                    last.text.startsWith("[WASL_CALL_CARD]|") -> {
                        val p = last.text.split("|")
                        val isVid = p.getOrNull(1).equals("video", ignoreCase = true)
                        val dir = p.getOrNull(2).orEmpty()
                        when {
                            dir == "MISSED" && isVid -> "📹 مكالمة فيديو فائتة"
                            dir == "MISSED" -> "📞 مكالمة صوتية فائتة"
                            isVid -> "📹 مكالمة فيديو"
                            else -> "📞 مكالمة صوتية"
                        }
                    }
                    else -> last.text
                }
            }
            val draft = getChatDraft(phone)
            val resolvedLastSeen = lastSeenMap[phone]
                ?: lastSeenMap.entries.firstOrNull { phonesMatch(it.key, phone) }?.value
                ?: 0L
            val isPeerOnline = phone in onlinePhones || onlinePhones.any { phonesMatch(it, phone) }
            ChatThread(
                peerPhone = phone,
                peerName = displayName,
                avatarBase64 = avatarMap[phone],
                lastMessage = if (draft.isNotBlank()) "مسودة: $draft" else lastPreview,
                lastTimestampMillis = last.timestampMillis,
                unreadCount = unreadMap[phone] ?: 0,
                isOnline = isPeerOnline,
                lastSeenMillis = resolvedLastSeen,
                isTyping = phone in typingPeers,
                isArchived = phone in archivedSet,
                isMuted = phone in mutedSet,
                isPinned = phone in pinnedSet,
                isHiddenVault = phone in vaultSet,
                draftText = draft
            )
        }.sortedWith(
            compareByDescending<ChatThread> { it.isPinned }
                .thenByDescending { it.lastTimestampMillis }
        )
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

    fun isLinkPreviewsEnabled(): Boolean = prefs.getBoolean(KEY_LINK_PREVIEWS_ENABLED, true)
    fun setLinkPreviewsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LINK_PREVIEWS_ENABLED, enabled).apply()
    }

    fun isAdaptiveVideoBitrateEnabled(): Boolean = prefs.getBoolean(KEY_ADAPTIVE_VIDEO_BITRATE, true)
    fun setAdaptiveVideoBitrateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADAPTIVE_VIDEO_BITRATE, enabled).apply()
    }

    fun getVerifiedPeers(): Set<String> = prefs.getStringSet(KEY_VERIFIED_PEERS, emptySet())?.toSet() ?: emptySet()
    fun setPeerVerified(phone: String, verified: Boolean): Set<String> {
        val norm = normalizePhone(phone)
        val set = getVerifiedPeers().toMutableSet()
        if (verified) set.add(norm) else set.remove(norm)
        prefs.edit().putStringSet(KEY_VERIFIED_PEERS, set).apply()
        return set
    }

    fun hasVaultPin(): Boolean = !prefs.getString(KEY_VAULT_PIN_HASH, null).isNullOrBlank()
    fun setVaultPin(pin: String?) {
        if (pin.isNullOrBlank()) {
            prefs.edit()
                .remove(KEY_VAULT_PIN_HASH)
                .remove("vault_pin_fails")
                .remove("vault_pin_lock_until")
                .apply()
        } else {
            val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
            val hash = pbkdf2VaultPin(pin, salt)
            val encoded = "PBKDF2_V1:" +
                android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP) + ":" +
                android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)
            prefs.edit()
                .putString(KEY_VAULT_PIN_HASH, encoded)
                .putInt("vault_pin_fails", 0)
                .putLong("vault_pin_lock_until", 0L)
                .apply()
        }
    }

    fun getVaultPinLockoutRemainingSeconds(): Long {
        val until = prefs.getLong("vault_pin_lock_until", 0L)
        return ((until - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    }

    fun verifyVaultPin(pin: String): Boolean {
        if (getVaultPinLockoutRemainingSeconds() > 0L) return false
        val stored = prefs.getString(KEY_VAULT_PIN_HASH, null) ?: return true
        val ok = if (stored.startsWith("PBKDF2_V1:")) {
            val parts = stored.removePrefix("PBKDF2_V1:").split(":")
            if (parts.size == 2) {
                val salt = android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP)
                val expected = android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)
                val actual = pbkdf2VaultPin(pin, salt)
                java.security.MessageDigest.isEqual(expected, actual)
            } else false
        } else {
            // Seamless one-time migration from legacy SHA-256 hash to PBKDF2
            val legacyActual = java.security.MessageDigest.getInstance("SHA-256")
                .digest("WASL_VAULT_PIN:$pin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            val matched = java.security.MessageDigest.isEqual(stored.toByteArray(), legacyActual.toByteArray())
            if (matched) setVaultPin(pin)
            matched
        }
        if (ok) {
            prefs.edit().putInt("vault_pin_fails", 0).putLong("vault_pin_lock_until", 0L).apply()
        } else {
            val fails = prefs.getInt("vault_pin_fails", 0) + 1
            val lockUntil = if (fails >= 5) System.currentTimeMillis() + 60_000L else 0L
            prefs.edit()
                .putInt("vault_pin_fails", if (fails >= 5) 0 else fails)
                .putLong("vault_pin_lock_until", lockUntil)
                .apply()
        }
        return ok
    }

    private fun pbkdf2VaultPin(pin: String, salt: ByteArray): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 100_000, 256)
        return try {
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun getBackupSchedule(): String = prefs.getString(KEY_BACKUP_SCHEDULE, "off") ?: "off"
    fun setBackupSchedule(mode: String) {
        prefs.edit().putString(KEY_BACKUP_SCHEDULE, mode).apply()
    }

    fun getLastBackupTimestamp(): Long = prefs.getLong(KEY_LAST_BACKUP_TS, 0L)
    fun setLastBackupTimestamp(ts: Long) {
        prefs.edit().putLong(KEY_LAST_BACKUP_TS, ts).apply()
    }

    /** Defaults to false (12-hour Arabic format ص/م). */
    fun isUse24HourFormat(): Boolean = prefs.getBoolean(KEY_USE_24H_FORMAT, false)
    fun setUse24HourFormat(use24h: Boolean) {
        prefs.edit().putBoolean(KEY_USE_24H_FORMAT, use24h).apply()
        com.example.webrtccall.ui.TimeFormatHelper.use24Hour = use24h
    }

    fun getAppLanguage(): com.example.webrtccall.ui.AppLanguage =
        com.example.webrtccall.ui.AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, "system"))

    fun setAppLanguage(lang: com.example.webrtccall.ui.AppLanguage) {
        prefs.edit().putString(KEY_APP_LANGUAGE, lang.code).apply()
        com.example.webrtccall.ui.WaslLocale.currentPreference = lang
    }

    fun getAccentPalette(): com.example.webrtccall.ui.theme.WaslAccentPalette =
        com.example.webrtccall.ui.theme.WaslAccentPalette.fromId(prefs.getString(KEY_ACCENT_PALETTE, "emerald"))

    fun setAccentPalette(palette: com.example.webrtccall.ui.theme.WaslAccentPalette) {
        prefs.edit().putString(KEY_ACCENT_PALETTE, palette.id).apply()
        com.example.webrtccall.ui.theme.WaslAccentPalette.current = palette
    }

    /** Opaque anonymous QR token (contains ZERO phone number & ZERO name). */
    fun getOrCreateOpaqueQrToken(): String {
        val existing = prefs.getString(KEY_OPAQUE_QR_TOKEN, null)
        if (!existing.isNullOrBlank() && existing.length >= 16) return existing
        return rotateOpaqueQrToken()
    }

    fun rotateOpaqueQrToken(): String {
        val bytes = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val token = android.util.Base64.encodeToString(bytes, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
        prefs.edit().putString(KEY_OPAQUE_QR_TOKEN, token).apply()
        return token
    }

    fun isProxyEnabled(): Boolean = prefs.getBoolean(KEY_PROXY_ENABLED, false)
    fun getProxyHost(): String = prefs.getString(KEY_PROXY_HOST, "127.0.0.1") ?: "127.0.0.1"
    fun getProxyPort(): Int = prefs.getInt(KEY_PROXY_PORT, 9050)
    fun getProxyType(): String = prefs.getString(KEY_PROXY_TYPE, "SOCKS5") ?: "SOCKS5"
    fun saveProxyConfig(enabled: Boolean, host: String, port: Int, type: String) {
        prefs.edit()
            .putBoolean(KEY_PROXY_ENABLED, enabled)
            .putString(KEY_PROXY_HOST, host.trim().ifBlank { "127.0.0.1" })
            .putInt(KEY_PROXY_PORT, port.coerceIn(1, 65535))
            .putString(KEY_PROXY_TYPE, if (type.equals("HTTP", ignoreCase = true)) "HTTP" else "SOCKS5")
            .apply()
        com.example.webrtccall.security.TlsPinningHelper.configureProxy(enabled, host, port, type)
    }

    fun loadMessagesPage(peerPhone: String, limit: Int = 50, beforeTimestampMillis: Long = Long.MAX_VALUE): List<DirectMessage> {
        val page = db.loadMessagesPage(peerPhone, limit, beforeTimestampMillis)
        if (beforeTimestampMillis == Long.MAX_VALUE) {
            peerMessageCache[normalizePhone(peerPhone)] = page.takeLast(80)
        }
        return page
    }

    fun countMessagesForPeer(peerPhone: String): Int = db.countMessagesForPeer(peerPhone)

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
        private val peerMessageCache = java.util.concurrent.ConcurrentHashMap<String, List<DirectMessage>>()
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
        private const val KEY_SQLITE_MIGRATED = "sqlite_messages_migrated_v2"
        private const val KEY_UNREAD_MAP = "unread_map"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_CHAT_WALLPAPER = "chat_wallpaper"
        private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        private const val KEY_BLOCKED_PHONES = "blocked_phones"
        private const val KEY_ARCHIVED_PHONES = "archived_phones"
        private const val KEY_MUTED_PHONES = "muted_phones"
        private const val KEY_SAVED_CONTACTS = "saved_contacts_map"
        private const val KEY_FAVORITE_CONTACTS = "favorite_contacts_set"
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
        private const val KEY_SAVED_ACCOUNTS = "saved_accounts_list"
        private const val KEY_PINNED_CHATS = "pinned_chats_set"
        private const val KEY_HIDDEN_VAULT_PHONES = "hidden_vault_phones_set"
        private const val KEY_CUSTOM_FOLDERS = "custom_chat_folders_json"
        private const val KEY_QUICK_REPLIES = "quick_replies_json"
        private val DEFAULT_QUICK_REPLIES = listOf(
            "السلام عليكم، كيف حالك؟",
            "مشغول الآن، سأتصل بك لاحقًا.",
            "تم الاستلام، شكرًا لك!",
            "في الطريق الآن."
        )
        private const val KEY_DRAFT_PREFIX = "chat_draft_"
        private const val KEY_BUBBLE_CORNER_DP = "bubble_corner_dp"
        private const val KEY_AUTO_LOCK_MINUTES = "auto_lock_minutes"
        private const val KEY_AUTO_CACHE_DAYS = "auto_cache_days"
        private const val KEY_POWER_SAVING = "power_saving_mode"
        private const val KEY_PRIVACY_ALLOW_EX = "privacy_allow_exceptions"
        private const val KEY_PRIVACY_DENY_EX = "privacy_deny_exceptions"
        private const val KEY_LINK_PREVIEWS_ENABLED = "link_previews_enabled"
        private const val KEY_ADAPTIVE_VIDEO_BITRATE = "adaptive_video_bitrate"
        private const val KEY_VERIFIED_PEERS = "verified_safety_peers"
        private const val KEY_VAULT_PIN_HASH = "vault_pin_hash_v1"
        private const val KEY_BACKUP_SCHEDULE = "backup_schedule_mode"
        private const val KEY_LAST_BACKUP_TS = "last_backup_timestamp"
        private const val KEY_USE_24H_FORMAT = "use_24h_time_format"
        private const val KEY_APP_LANGUAGE = "app_language_pref"
        private const val KEY_ACCENT_PALETTE = "accent_palette_pref"
        private const val KEY_OPAQUE_QR_TOKEN = "opaque_qr_token_v1"
        private const val KEY_PROXY_ENABLED = "proxy_enabled"
        private const val KEY_PROXY_HOST = "proxy_host"
        private const val KEY_PROXY_PORT = "proxy_port"
        private const val KEY_PROXY_TYPE = "proxy_type"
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
            if (trimmed.startsWith("bt_") || trimmed.startsWith("offline_")) return trimmed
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
            if (normA.startsWith("bt_") || normA.startsWith("offline_") ||
                normB.startsWith("bt_") || normB.startsWith("offline_")
            ) return false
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

        fun hashPhoneCoreSha256(raw: String): String? {
            val core = phoneCoreKey(raw)
            if (core.length < 7) return null
            return runCatching {
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest(core.toByteArray(Charsets.UTF_8))
                digest.joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }

        /**
         * Telegram/WhatsApp-grade Arabic smart relative last-seen formatter:
         * moments -> minutes -> hours -> yesterday -> days -> full date.
         * Supports reciprocal privacy sentinel (-1L => "آخر ظهور قريبًا").
         */
        fun formatSmartLastSeen(lastSeenMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
            return com.example.webrtccall.ui.TimeFormatHelper.formatSmartLastSeen(lastSeenMillis, nowMillis)
        }

        fun mergeRooms(
            localRooms: List<ChatRoom>,
            remoteRooms: List<ChatRoom>,
            explicitlyLeftIds: Set<String> = emptySet()
        ): List<ChatRoom> {
            val byId = LinkedHashMap<String, ChatRoom>()
            localRooms.filterNot { it.id in explicitlyLeftIds }.forEach { byId[it.id] = it }
            remoteRooms.filterNot { it.id in explicitlyLeftIds }.forEach { remote ->
                val existing = byId[remote.id]
                if (existing == null) {
                    byId[remote.id] = remote
                } else {
                    val mergedMsgs = (existing.messages + remote.messages)
                        .associateBy { it.id }
                        .values
                        .sortedBy { it.timestampMillis }
                    byId[remote.id] = remote.copy(
                        members = (existing.members + remote.members).distinct(),
                        memberCount = maxOf(remote.memberCount, (existing.members + remote.members).distinct().size),
                        messages = mergedMsgs
                    )
                }
            }
            return byId.values.toList()
        }
    }
}

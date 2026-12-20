package com.example.webrtccall.security

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.model.CallDirection
import com.example.webrtccall.model.CallHistoryItem
import com.example.webrtccall.model.CallType
import com.example.webrtccall.model.DirectMessage
import com.example.webrtccall.model.MessageKind
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected AES-256-GCM encrypted backup & restore for Wasl chats, contacts, and call history.
 * Format: WASL_BACKUP_V1:<saltB64>:<ivB64>:<ciphertextB64>
 */
object EncryptedBackupManager {

    private const val PREFIX = "WASL_BACKUP_V1:"
    private const val PBKDF2_ITERATIONS = 100_000

    fun exportToUri(context: Context, uri: Uri, passphrase: String): Result<Int> = runCatching {
        require(passphrase.length >= 6) { "كلمة مرور النسخة الاحتياطية يجب أن تكون 6 أحرف على الأقل" }
        val storage = CallStorage(context)
        val messages = storage.loadAllMessages()
        val contacts = storage.getSavedContactsMap()
        val calls = storage.loadCallHistory()

        val root = JSONObject().apply {
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("userName", storage.getUserName())
            put("username", storage.getUsername())
            put("bio", storage.getBio())
            put("contacts", JSONObject().apply { contacts.forEach { (k, v) -> put(k, v) } })
            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    put(
                        JSONObject().apply {
                            put("id", m.id)
                            put("peerPhone", m.peerPhone)
                            put("peerName", m.peerName)
                            put("text", m.text)
                            put("isFromMe", m.isFromMe)
                            put("kind", m.kind.raw)
                            put("replyToId", m.replyToId ?: JSONObject.NULL)
                            put("replyToPreview", m.replyToPreview ?: JSONObject.NULL)
                            put("isEdited", m.isEdited)
                            put("reaction", m.reaction ?: JSONObject.NULL)
                            put("durationSec", m.durationSec)
                            put("timestampMillis", m.timestampMillis)
                            put("isDelivered", m.isDelivered)
                            put("isRead", m.isRead)
                        }
                    )
                }
            })
            put("calls", JSONArray().apply {
                calls.forEach { c ->
                    put(
                        JSONObject().apply {
                            put("id", c.id)
                            put("remoteUserId", c.remoteUserId)
                            put("remoteUserName", c.remoteUserName)
                            put("callType", c.callType.raw)
                            put("direction", c.direction.name)
                            put("durationSeconds", c.durationSeconds)
                            put("timestampMillis", c.timestampMillis)
                        }
                    )
                }
            })
            val roomsFile = File(context.applicationContext.filesDir, "wasl_rooms_cache.enc")
            if (roomsFile.exists()) {
                val crypto = DeviceCryptoManager(context.applicationContext)
                val roomsPlain = String(crypto.decryptLocalBytes(roomsFile.readBytes()), Charsets.UTF_8)
                put("roomsRawJson", roomsPlain)
            }
        }

        val jsonStr = root.toString()
        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(jsonStr.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val envelope = JSONObject().apply {
            put("sha256", sha256)
            put("payload", jsonStr)
        }.toString()

        val encrypted = encryptString(envelope, passphrase)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(encrypted.toByteArray(Charsets.UTF_8))
        } ?: error("تعذّر فتح ملف الحفظ")

        messages.size
    }

    fun importFromUri(context: Context, uri: Uri, passphrase: String): Result<String> = runCatching {
        require(passphrase.isNotBlank()) { "يرجى إدخال كلمة مرور النسخة الاحتياطية" }
        val raw = context.contentResolver.openInputStream(uri)?.use { inp ->
            inp.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("تعذّر قراءة الملف")

        val decrypted = decryptString(raw.trim(), passphrase)
        val parsed = JSONObject(decrypted)
        val root = if (parsed.has("sha256") && parsed.has("payload")) {
            val payloadStr = parsed.getString("payload")
            val expectedHash = parsed.getString("sha256")
            val actualHash = MessageDigest.getInstance("SHA-256")
                .digest(payloadStr.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            require(MessageDigest.isEqual(expectedHash.toByteArray(), actualHash.toByteArray())) {
                "فشل التحقق من سلامة الملف (SHA-256) — الملف تالف أو تم التلاعب به"
            }
            JSONObject(payloadStr)
        } else {
            parsed
        }
        val storage = CallStorage(context)

        root.optString("roomsRawJson").takeIf { it.isNotBlank() }?.let { roomsJson ->
            val crypto = DeviceCryptoManager(context.applicationContext)
            val encBytes = crypto.encryptLocalBytes(roomsJson.toByteArray(Charsets.UTF_8))
            File(context.applicationContext.filesDir, "wasl_rooms_cache.enc").writeBytes(encBytes)
        }

        root.optString("userName").takeIf { it.isNotBlank() }?.let { storage.setUserName(it) }
        root.optString("username").takeIf { it.isNotBlank() }?.let { storage.setUsername(it) }
        root.optString("bio").takeIf { it.isNotBlank() }?.let { storage.setBio(it) }

        var importedContacts = 0
        root.optJSONObject("contacts")?.let { obj ->
            val map = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k, k)
            }
            if (map.isNotEmpty()) {
                storage.mergeSavedContacts(map)
                importedContacts = map.size
            }
        }

        var importedMsgs = 0
        root.optJSONArray("messages")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val msg = DirectMessage(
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
                    durationSec = obj.optInt("durationSec", 0),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                    isDelivered = obj.optBoolean("isDelivered", true),
                    isRead = obj.optBoolean("isRead", true)
                )
                if (msg.id.isNotBlank()) {
                    storage.addDirectMessage(msg)
                    importedMsgs++
                }
            }
        }

        var importedCalls = 0
        root.optJSONArray("calls")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val dir = runCatching { CallDirection.valueOf(obj.optString("direction")) }
                    .getOrDefault(CallDirection.OUTGOING)
                storage.addCallHistory(
                    CallHistoryItem(
                        id = obj.optString("id"),
                        remoteUserId = obj.optString("remoteUserId"),
                        remoteUserName = obj.optString("remoteUserName"),
                        callType = CallType.fromRaw(obj.optString("callType")),
                        direction = dir,
                        durationSeconds = obj.optLong("durationSeconds", 0L),
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                    )
                )
                importedCalls++
            }
        }

        "تمت الاستعادة بنجاح: $importedMsgs رسالة، $importedContacts جهة اتصال، $importedCalls مكالمة"
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun encryptString(plain: String, passphrase: String): String {
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX +
            Base64.encodeToString(salt, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ct, Base64.NO_WRAP)
    }

    private fun decryptString(encoded: String, passphrase: String): String {
        require(encoded.startsWith(PREFIX)) { "تنسيق ملف النسخة الاحتياطية غير صالح" }
        val parts = encoded.removePrefix(PREFIX).split(":")
        require(parts.size == 3) { "ملف النسخة الاحتياطية تالف" }
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ct = Base64.decode(parts[2], Base64.NO_WRAP)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = runCatching { cipher.doFinal(ct) }
            .getOrElse { throw IllegalArgumentException("كلمة المرور غير صحيحة أو الملف تالف") }
        return String(plain, Charsets.UTF_8)
    }
}

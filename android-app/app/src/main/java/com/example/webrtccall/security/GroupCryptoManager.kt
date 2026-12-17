package com.example.webrtccall.security

import android.content.Context
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Group End-to-End Encryption (Group E2EE) using per-room 256-bit AES-GCM keys.
 * Room keys are generated on-device and distributed to group members encrypted
 * via each member's ECDH P-256 public key — the signaling server never sees plaintext.
 * Wire format: WASL_GRP_E2EE_V1:<ivB64>:<ciphertextB64>
 */
class GroupCryptoManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateRoomKey(roomId: String): String {
        val existing = prefs.getString("$KEY_PREFIX$roomId", null)
        if (!existing.isNullOrBlank()) return existing
        val fresh = generateRoomKeyBase64()
        prefs.edit().putString("$KEY_PREFIX$roomId", fresh).apply()
        return fresh
    }

    fun getRoomKey(roomId: String): String? =
        prefs.getString("$KEY_PREFIX$roomId", null)?.takeIf { it.isNotBlank() }

    fun saveRoomKey(roomId: String, keyBase64: String) {
        if (roomId.isBlank() || keyBase64.isBlank()) return
        prefs.edit().putString("$KEY_PREFIX$roomId", keyBase64).apply()
    }

    fun encryptForRoom(roomId: String, plainText: String): String {
        val keyB64 = getOrCreateRoomKey(roomId)
        return encryptWithKeyBase64(keyB64, plainText)
    }

    fun decryptForRoom(roomId: String, payload: String): String {
        if (!payload.startsWith(PREFIX)) return payload
        val keyB64 = getRoomKey(roomId) ?: return "🔒 رسالة مشفّرة (بانتظار مفتاح المجموعة)"
        return decryptWithKeyBase64(keyB64, payload) ?: "🔒 تعذّر فك تشفير الرسالة"
    }

    companion object {
        private const val PREFS_NAME = "wasl_group_e2ee_keys"
        private const val KEY_PREFIX = "room_key_"
        const val PREFIX = "WASL_GRP_E2EE_V1:"

        fun generateRoomKeyBase64(): String {
            val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
            return Base64.getEncoder().encodeToString(raw)
        }

        fun encryptWithKeyBase64(keyBase64: String, plainText: String): String {
            val keyBytes = Base64.getDecoder().decode(keyBase64)
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val enc = Base64.getEncoder()
            return PREFIX + enc.encodeToString(iv) + ":" + enc.encodeToString(ct)
        }

        fun decryptWithKeyBase64(keyBase64: String, payload: String): String? {
            if (!payload.startsWith(PREFIX)) return payload
            return runCatching {
                val parts = payload.removePrefix(PREFIX).split(":")
                if (parts.size != 2) return null
                val dec = Base64.getDecoder()
                val keyBytes = dec.decode(keyBase64)
                val iv = dec.decode(parts[0])
                val ct = dec.decode(parts[1])
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            }.getOrNull()
        }
    }
}

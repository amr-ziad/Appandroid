package com.example.webrtccall.security

import android.content.Context
import java.security.SecureRandom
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

    // Hardware-backed AES-256-GCM encrypted preferences (zero plaintext group keys at rest)
    private val prefs: android.content.SharedPreferences =
        EncryptedPrefsWrapper(context.applicationContext, PREFS_NAME)

    fun getOrCreateRoomKey(roomId: String): String {
        val existing = prefs.getString("$KEY_PREFIX$roomId", null)
        if (!existing.isNullOrBlank()) return existing
        val fresh = generateRoomKeyBase64()
        prefs.edit().putString("$KEY_PREFIX$roomId", fresh).apply()
        return fresh
    }

    /**
     * Rotates the room's 256-bit AES-GCM key immediately (Post-Compromise Secrecy when a member is removed).
     */
    fun rotateRoomKey(roomId: String): String {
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
            return encodeBase64(raw)
        }

        fun encryptWithKeyBase64(keyBase64: String, plainText: String): String {
            val keyBytes = decodeBase64(keyBase64)
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            return PREFIX + encodeBase64(iv) + ":" + encodeBase64(ct)
        }

        fun decryptWithKeyBase64(keyBase64: String, payload: String): String? {
            if (!payload.startsWith(PREFIX)) return payload
            return runCatching {
                val parts = payload.removePrefix(PREFIX).split(":")
                if (parts.size != 2) return null
                val keyBytes = decodeBase64(keyBase64)
                val iv = decodeBase64(parts[0])
                val ct = decodeBase64(parts[1])
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            }.getOrNull()
        }

        /**
         * Blind Rooms metadata encryption: hides group name & description from the signaling server.
         */
        fun encryptRoomMetadata(keyBase64: String, name: String, description: String): String {
            val nameLen = name.length
            val payload = "$nameLen:$name$description"
            return "WASL_GRP_META_V1:" + encryptWithKeyBase64(keyBase64, payload)
        }

        fun decryptRoomMetadata(keyBase64: String, blob: String): Pair<String, String>? {
            if (!blob.startsWith("WASL_GRP_META_V1:")) return null
            val plain = decryptWithKeyBase64(keyBase64, blob.removePrefix("WASL_GRP_META_V1:")) ?: return null
            val sep = plain.indexOf(':')
            if (sep <= 0) return null
            val nameLen = plain.substring(0, sep).toIntOrNull() ?: return null
            val rest = plain.substring(sep + 1)
            if (nameLen < 0 || nameLen > rest.length) return null
            return rest.substring(0, nameLen) to rest.substring(nameLen)
        }

        private const val B64_TABLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        private fun encodeBase64(data: ByteArray): String {
            val out = StringBuilder(((data.size + 2) / 3) * 4)
            var i = 0
            while (i < data.size) {
                val b0 = data[i++].toInt() and 0xFF
                val b1 = if (i < data.size) data[i++].toInt() and 0xFF else -1
                val b2 = if (i < data.size) data[i++].toInt() and 0xFF else -1
                out.append(B64_TABLE[b0 ushr 2])
                out.append(B64_TABLE[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 ushr 4 else 0)])
                out.append(if (b1 >= 0) B64_TABLE[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 ushr 6 else 0)] else '=')
                out.append(if (b2 >= 0) B64_TABLE[b2 and 0x3F] else '=')
            }
            return out.toString()
        }

        private fun decodeBase64(input: String): ByteArray {
            val clean = input.filter { !it.isWhitespace() }
            val buf = java.io.ByteArrayOutputStream((clean.length * 3) / 4)
            var i = 0
            while (i + 3 < clean.length) {
                val c0 = B64_TABLE.indexOf(clean[i++])
                val c1 = B64_TABLE.indexOf(clean[i++])
                val c2Ch = clean[i++]
                val c3Ch = clean[i++]
                val c2 = if (c2Ch == '=') -1 else B64_TABLE.indexOf(c2Ch)
                val c3 = if (c3Ch == '=') -1 else B64_TABLE.indexOf(c3Ch)
                if (c0 < 0 || c1 < 0) break
                buf.write(((c0 shl 2) or (c1 ushr 4)) and 0xFF)
                if (c2 >= 0) {
                    buf.write((((c1 and 0x0F) shl 4) or (c2 ushr 2)) and 0xFF)
                    if (c3 >= 0) {
                        buf.write((((c2 and 0x03) shl 6) or c3) and 0xFF)
                    }
                }
            }
            return buf.toByteArray()
        }
    }
}

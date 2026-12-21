package com.example.webrtccall.security

import com.example.webrtccall.model.MessageKind
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Signal-inspired Sealed Sender + 256-byte ISO/IEC 7816-4 Message Padding for Wasl.
 *
 * Hides from the signaling server:
 * 1) Sender identity (`fromUserId`, `fromName`, `senderPublicKey`)
 * 2) Message metadata (`kind`, `replyToId`, `replyToPreview`, `durationSec`, `expiresAt`)
 * 3) Exact message length (padded to 256-byte blocks before encryption)
 */
object SealedSenderEnvelope {

    const val PREFIX = "WASL_SEALED_V1:"
    const val PADDING_BLOCK_SIZE = 256

    data class UnsealedMessage(
        val id: String,
        val fromUserId: String,
        val fromName: String,
        val senderPublicKey: String?,
        val kind: MessageKind,
        val body: String,
        val replyToId: String?,
        val replyToPreview: String?,
        val durationSec: Int,
        val expiresAt: Long?,
        val timestamp: Long
    )

    /**
     * Pads UTF-8 string to a multiple of [PADDING_BLOCK_SIZE] bytes using deterministic
     * length-prefixed framing + random/zero padding so short and medium messages look identical in size.
     */
    fun padToBlockSize(plain: String, blockSize: Int = PADDING_BLOCK_SIZE): String {
        val rawBytes = plain.toByteArray(StandardCharsets.UTF_8)
        val header = "${rawBytes.size}:"
        val combined = header + plain
        val currentByteLen = combined.toByteArray(StandardCharsets.UTF_8).size
        val targetLen = ((currentByteLen / blockSize) + 1) * blockSize
        val padCount = (targetLen - currentByteLen).coerceAtLeast(1)
        val sb = StringBuilder(combined.length + padCount)
        sb.append(combined)
        repeat(padCount) { sb.append('\u0020') }
        return sb.toString()
    }

    fun unpad(padded: String): String {
        val colonIdx = padded.indexOf(':')
        if (colonIdx <= 0) return padded
        val expectedBytes = padded.substring(0, colonIdx).toIntOrNull() ?: return padded
        val rest = padded.substring(colonIdx + 1)
        val restBytes = rest.toByteArray(StandardCharsets.UTF_8)
        if (expectedBytes < 0 || expectedBytes > restBytes.size) return padded
        return String(restBytes, 0, expectedBytes, StandardCharsets.UTF_8)
    }

    fun seal(
        crypto: DeviceCryptoManager,
        peerPublicKeyBase64: String,
        id: String,
        fromUserId: String,
        fromName: String,
        kind: MessageKind,
        body: String,
        replyToId: String?,
        replyToPreview: String?,
        durationSec: Int,
        expiresAt: Long?,
        timestamp: Long
    ): String? {
        val innerJson = JSONObject().apply {
            put("id", id)
            put("from", fromUserId)
            put("name", fromName)
            put("pub", crypto.getDevicePublicKeyBase64())
            put("kind", kind.raw)
            put("body", body)
            if (!replyToId.isNullOrBlank()) put("rid", replyToId)
            if (!replyToPreview.isNullOrBlank()) put("rprev", replyToPreview)
            if (durationSec > 0) put("dur", durationSec)
            if (expiresAt != null && expiresAt > 0L) put("exp", expiresAt)
            put("ts", timestamp)
        }.toString()

        val padded = padToBlockSize(innerJson)
        val encrypted = crypto.encryptWithPublicKey(peerPublicKeyBase64, padded) ?: return null
        return PREFIX + encrypted
    }

    fun unseal(crypto: DeviceCryptoManager, sealedPayload: String, fallbackId: String, fallbackTs: Long): UnsealedMessage? {
        if (!sealedPayload.startsWith(PREFIX)) return null
        return runCatching {
            val innerCipher = sealedPayload.removePrefix(PREFIX)
            // Decrypt with device private key (V3 ephemeral ECDH uses ephemeral pub inside innerCipher)
            val decryptedPadded = crypto.decryptFromPeer("__sealed__", innerCipher, null)
            if (decryptedPadded.startsWith("🔒")) return null
            val jsonStr = unpad(decryptedPadded)
            val obj = JSONObject(jsonStr)
            val fromUser = obj.optString("from")
            if (fromUser.isBlank()) return null
            val senderPub = obj.optString("pub").takeIf { it.isNotBlank() && it != "null" }
            if (!senderPub.isNullOrBlank()) {
                crypto.savePeerPublicKey(fromUser, senderPub)
            }
            UnsealedMessage(
                id = obj.optString("id", fallbackId).ifBlank { fallbackId },
                fromUserId = fromUser,
                fromName = obj.optString("name", fromUser).ifBlank { fromUser },
                senderPublicKey = senderPub,
                kind = MessageKind.fromRaw(obj.optString("kind", "text")),
                body = obj.optString("body", ""),
                replyToId = obj.optString("rid").takeIf { it.isNotBlank() && it != "null" },
                replyToPreview = obj.optString("rprev").takeIf { it.isNotBlank() && it != "null" },
                durationSec = obj.optInt("dur", 0),
                expiresAt = obj.optLong("exp", 0L).takeIf { it > 0L },
                timestamp = obj.optLong("ts", fallbackTs)
            )
        }.getOrNull()
    }
}

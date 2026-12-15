package com.example.webrtccall.security

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic utilities for WebRTC Call verification & P2P chat protection:
 * - Extracts DTLS-SRTP SHA-256 certificate fingerprints from local & remote SDPs
 * - Computes a deterministic Short Authentication String (SAS) security code (XXXX-XXXX)
 *   that matches on both devices to detect any Man-in-the-Middle tampering
 * - Provides AES-256-GCM authenticated encryption for P2P DataChannel chat messages
 */
object CallSecurity {

    private val fingerprintRegex = Regex(
        pattern = """a=fingerprint:sha-256\s+([0-9A-Fa-f:]+)""",
        option = RegexOption.IGNORE_CASE
    )
    private val secureRandom = SecureRandom()

    fun extractDtlsFingerprint(sdp: String?): String? {
        if (sdp.isNullOrBlank()) return null
        return fingerprintRegex.find(sdp)?.groupValues?.getOrNull(1)?.uppercase()
    }

    fun computeVerificationCode(localFingerprint: String, remoteFingerprint: String): String {
        val sorted = listOf(localFingerprint.uppercase(), remoteFingerprint.uppercase()).sorted()
        val combined = "${sorted[0]}|${sorted[1]}|WEBRTC-E2E-SAS-V1"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(combined.toByteArray(StandardCharsets.UTF_8))

        val hex = digest.take(4).joinToString("") { "%02X".format(it) }
        return "${hex.substring(0, 4)}-${hex.substring(4, 8)}"
    }

    fun deriveChatKey(localFingerprint: String, remoteFingerprint: String): SecretKey {
        val sorted = listOf(localFingerprint.uppercase(), remoteFingerprint.uppercase()).sorted()
        val material = "${sorted[0]}|${sorted[1]}|WEBRTC-AES256-CHAT-KEY"
        val keyBytes = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptChatMessage(plainText: String, key: SecretKey): String {
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = iv + cipherBytes
        return "E2E1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptChatMessage(payload: String, key: SecretKey?): String {
        if (!payload.startsWith("E2E1:") || key == null) return payload
        return runCatching {
            val raw = Base64.decode(payload.removePrefix("E2E1:"), Base64.NO_WRAP)
            if (raw.size <= 12) return payload
            val iv = raw.copyOfRange(0, 12)
            val cipherBytes = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrDefault(payload)
    }
}

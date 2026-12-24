package com.example.webrtccall.media

import android.util.Base64
import android.util.Log
import com.example.webrtccall.security.TlsPinningHelper
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Zero-Knowledge Chunked Encrypted HTTP Media Client (supports large files/videos up to 25MB).
 *
 * Security Flow:
 * 1. Generates a random one-time 256-bit AES-GCM key + 12-byte IV on the sender's device.
 * 2. Encrypts the entire file locally BEFORE any bytes leave the phone.
 * 3. Streams the ciphertext in 64KB chunks to POST /api/media/upload with live progress (0..100%).
 * 4. Returns an `EncryptedMediaDescriptor` (mediaId + keyB64 + ivB64) sent strictly inside the E2EE chat message.
 * 5. Server only ever holds opaque AES-256-GCM ciphertext and auto-purges it after 24h.
 */
object EncryptedChunkedMediaClient {

    private const val TAG = "ChunkedMediaClient"
    private const val CHUNK_SIZE = 64 * 1024
    const val MAX_CHUNKED_BYTES = 25 * 1024 * 1024

    data class EncryptedMediaDescriptor(
        val mediaId: String,
        val keyBase64: String,
        val ivBase64: String,
        val sizeBytes: Long
    )

    fun encryptAndUpload(
        serverBaseUrl: String,
        plainBytes: ByteArray,
        onProgress: (Int) -> Unit = {}
    ): EncryptedMediaDescriptor? {
        if (plainBytes.isEmpty() || plainBytes.size > MAX_CHUNKED_BYTES) return null
        val rng = SecureRandom()
        val keyBytes = ByteArray(32).also { rng.nextBytes(it) }
        val ivBytes = ByteArray(12).also { rng.nextBytes(it) }
        val cipherBytes = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, ivBytes))
            cipher.doFinal(plainBytes)
        }.getOrNull() ?: return null

        // Resilient 3-attempt automatic retry with backoff for weak/unstable mobile networks
        val backoffMs = longArrayOf(0L, 1200L, 2800L)
        for (attempt in backoffMs.indices) {
            if (backoffMs[attempt] > 0L) {
                runCatching { Thread.sleep(backoffMs[attempt]) }
            }
            val result = runCatching {
                val endpoint = "${serverBaseUrl.trimEnd('/')}/api/media/upload"
                val conn = TlsPinningHelper.openSecureConnection(endpoint, readTimeoutMs = 60_000)
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setChunkedStreamingMode(CHUNK_SIZE)
                conn.setRequestProperty("Content-Type", "application/octet-stream")

                conn.outputStream.use { out ->
                    var offset = 0
                    while (offset < cipherBytes.size) {
                        val len = minOf(CHUNK_SIZE, cipherBytes.size - offset)
                        out.write(cipherBytes, offset, len)
                        offset += len
                        val pct = ((offset * 100L) / cipherBytes.size).toInt().coerceIn(1, 99)
                        onProgress(pct)
                    }
                    out.flush()
                }

                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val mediaId = json.optString("mediaId")
                if (mediaId.isBlank()) return@runCatching null
                onProgress(100)

                EncryptedMediaDescriptor(
                    mediaId = mediaId,
                    keyBase64 = Base64.encodeToString(keyBytes, Base64.NO_WRAP),
                    ivBase64 = Base64.encodeToString(ivBytes, Base64.NO_WRAP),
                    sizeBytes = plainBytes.size.toLong()
                )
            }.onFailure {
                Log.w(TAG, "Chunked media upload attempt ${attempt + 1} failed: ${it.message}")
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    fun downloadAndDecrypt(
        serverBaseUrl: String,
        mediaId: String,
        keyBase64: String,
        ivBase64: String
    ): ByteArray? {
        if (mediaId.isBlank() || keyBase64.isBlank() || ivBase64.isBlank()) return null
        return runCatching {
            val endpoint = "${serverBaseUrl.trimEnd('/')}/api/media/$mediaId"
            val conn = TlsPinningHelper.openSecureConnection(endpoint, readTimeoutMs = 60_000)
            conn.requestMethod = "GET"
            if (conn.responseCode !in 200..299) return null

            val buffer = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val chunk = ByteArray(CHUNK_SIZE)
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    buffer.write(chunk, 0, read)
                }
            }
            val cipherBytes = buffer.toByteArray()
            val keyBytes = Base64.decode(keyBase64, Base64.NO_WRAP)
            val ivBytes = Base64.decode(ivBase64, Base64.NO_WRAP)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, ivBytes))
            cipher.doFinal(cipherBytes)
        }.onFailure {
            Log.e(TAG, "Chunked encrypted media download/decrypt failed", it)
        }.getOrNull()
    }
}

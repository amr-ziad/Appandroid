package com.example.webrtccall.media

import android.util.Base64
import android.util.Log
import com.example.webrtccall.security.TlsPinningHelper
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Zero-Knowledge Resumable Chunked Encrypted HTTP Media Client (up to 25MB).
 *
 * - Encrypts locally with AES-256-GCM BEFORE any byte leaves the phone.
 * - Uploads in resumable 192KB chunks via /api/media/resumable endpoints so if internet drops
 *   at e.g. 43%, the exact byte offset is preserved and automatically resumes from 43% -> 100%
 *   when connectivity returns (no re-uploading already sent bytes!).
 * - Supports live cancellation via cancelUpload(messageId).
 * - Gracefully falls back to /api/media/upload if an older server does not support resumable routes.
 */
object EncryptedChunkedMediaClient {

    private const val TAG = "ChunkedMediaClient"
    private const val CHUNK_SIZE = 64 * 1024
    private const val RESUMABLE_PART_SIZE = 192 * 1024
    const val MAX_CHUNKED_BYTES = 25 * 1024 * 1024
    const val MEDIA_POINTER_PREFIX = "[WASL_MEDIA_V1]|"

    fun encodePointer(
        desc: EncryptedMediaDescriptor,
        name: String = "",
        mime: String = ""
    ): String {
        val safeName = name.replace("|", "_").take(80)
        val safeMime = mime.replace("|", "_").take(64)
        return "$MEDIA_POINTER_PREFIX${desc.mediaId}|${desc.keyBase64}|${desc.ivBase64}|${desc.sizeBytes}|$safeName|$safeMime"
    }

    /**
     * Resolves an incoming [WASL_MEDIA_V1] pointer by downloading & decrypting the AES-256-GCM blob
     * from the server and persisting it into EncryptedMediaStore. Returns null if not a pointer.
     */
    fun resolveIncomingMediaPointer(
        context: android.content.Context,
        msgId: String,
        kind: com.example.webrtccall.model.MessageKind,
        body: String
    ): String? {
        if (!body.startsWith(MEDIA_POINTER_PREFIX)) return null
        val parts = body.removePrefix(MEDIA_POINTER_PREFIX).split("|")
        if (parts.size < 4) return null
        val mediaId = parts[0]
        val keyB64 = parts[1]
        val ivB64 = parts[2]
        val sizeBytes = parts[3].toLongOrNull() ?: 0L
        val name = parts.getOrNull(4).orEmpty().ifBlank { if (kind == com.example.webrtccall.model.MessageKind.VIDEO) "video.mp4" else "file" }
        val mime = parts.getOrNull(5).orEmpty().ifBlank { if (kind == com.example.webrtccall.model.MessageKind.VIDEO) "video/mp4" else "application/octet-stream" }

        val plainBytes = downloadAndDecrypt(
            serverBaseUrl = com.example.webrtccall.BuildConfig.SIGNALING_URL,
            mediaId = mediaId,
            keyBase64 = keyB64,
            ivBase64 = ivB64
        ) ?: return null

        return when (kind) {
            com.example.webrtccall.model.MessageKind.IMAGE,
            com.example.webrtccall.model.MessageKind.VOICE -> {
                val b64 = Base64.encodeToString(plainBytes, Base64.NO_WRAP)
                com.example.webrtccall.data.EncryptedMediaStore.saveBase64AsEncryptedFile(context, msgId, b64)
            }
            com.example.webrtccall.model.MessageKind.VIDEO,
            com.example.webrtccall.model.MessageKind.FILE -> {
                val wireStr = String(plainBytes, Charsets.UTF_8)
                if (wireStr.startsWith("{")) {
                    FileMediaHelper.persistIncomingWirePayload(context, msgId, wireStr)
                } else {
                    val b64 = Base64.encodeToString(plainBytes, Base64.NO_WRAP)
                    val storedRef = com.example.webrtccall.data.EncryptedMediaStore.saveBase64AsEncryptedFile(context, msgId, b64)
                    "DOC|$name|$mime|${if (sizeBytes > 0) sizeBytes else plainBytes.size.toLong()}|$storedRef"
                }
            }
            else -> null
        }
    }

    data class EncryptedMediaDescriptor(
        val mediaId: String,
        val keyBase64: String,
        val ivBase64: String,
        val sizeBytes: Long
    )

    data class UploadCheckpoint(
        val messageId: String,
        val uploadId: String,
        val uploadedBytes: Int,
        val totalBytes: Int,
        val percent: Int,
        val isPausedOffline: Boolean = false
    )

    private val checkpoints = ConcurrentHashMap<String, UploadCheckpoint>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var checkpointFile: java.io.File? = null

    fun initDiskPersistence(context: android.content.Context) {
        if (checkpointFile != null) return
        val file = java.io.File(context.applicationContext.cacheDir, "wasl_upload_checkpoints.json")
        checkpointFile = file
        runCatching {
            if (file.exists()) {
                val arr = org.json.JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cp = UploadCheckpoint(
                        messageId = o.optString("messageId"),
                        uploadId = o.optString("uploadId"),
                        uploadedBytes = o.optInt("uploadedBytes"),
                        totalBytes = o.optInt("totalBytes"),
                        percent = o.optInt("percent"),
                        isPausedOffline = true
                    )
                    if (cp.messageId.isNotBlank() && cp.uploadId.isNotBlank()) {
                        checkpoints[cp.messageId] = cp
                    }
                }
            }
        }
    }

    private fun saveCheckpointsToDisk() {
        val file = checkpointFile ?: return
        runCatching {
            val arr = org.json.JSONArray()
            checkpoints.values.forEach { cp ->
                arr.put(JSONObject().apply {
                    put("messageId", cp.messageId)
                    put("uploadId", cp.uploadId)
                    put("uploadedBytes", cp.uploadedBytes)
                    put("totalBytes", cp.totalBytes)
                    put("percent", cp.percent)
                })
            }
            file.writeText(arr.toString())
        }
    }

    fun cancelUpload(messageId: String) {
        if (messageId.isBlank()) return
        cancelledIds.add(messageId)
        checkpoints.remove(messageId)
        saveCheckpointsToDisk()
    }

    fun isCancelled(messageId: String): Boolean = messageId.isNotBlank() && cancelledIds.contains(messageId)

    fun getCheckpoint(messageId: String): UploadCheckpoint? = checkpoints[messageId]

    fun clearCheckpoint(messageId: String) {
        checkpoints.remove(messageId)
        cancelledIds.remove(messageId)
        saveCheckpointsToDisk()
    }

    private fun attachAuthHeader(conn: java.net.HttpURLConnection) {
        val token = com.example.webrtccall.service.AppConnectionManager.getCurrentAuthToken()
        if (!token.isNullOrBlank()) {
            conn.setRequestProperty("Authorization", "Bearer $token")
        }
    }

    fun encryptAndUpload(
        serverBaseUrl: String,
        plainBytes: ByteArray,
        messageId: String = "",
        onProgress: (Int) -> Unit = {},
        onPausedOffline: (Int) -> Unit = {}
    ): EncryptedMediaDescriptor? {
        if (plainBytes.isEmpty() || plainBytes.size > MAX_CHUNKED_BYTES) return null
        if (isCancelled(messageId)) return null

        val rng = SecureRandom()
        val keyBytes = ByteArray(32).also { rng.nextBytes(it) }
        val ivBytes = ByteArray(12).also { rng.nextBytes(it) }
        val cipherBytes = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, ivBytes))
            cipher.doFinal(plainBytes)
        }.getOrNull() ?: return null

        val keyB64 = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(ivBytes, Base64.NO_WRAP)

        // 1. Try true byte-offset resumable upload first
        val resumable = uploadResumableCiphertext(
            serverBaseUrl = serverBaseUrl,
            cipherBytes = cipherBytes,
            plainSizeBytes = plainBytes.size.toLong(),
            keyB64 = keyB64,
            ivB64 = ivB64,
            messageId = messageId,
            onProgress = onProgress,
            onPausedOffline = onPausedOffline
        )
        if (resumable != null) return resumable
        if (isCancelled(messageId)) return null

        // 2. Fallback to standard single-stream chunked upload for older servers
        val backoffMs = longArrayOf(0L, 1200L, 2800L)
        for (attempt in backoffMs.indices) {
            if (isCancelled(messageId)) return null
            if (backoffMs[attempt] > 0L) {
                runCatching { Thread.sleep(backoffMs[attempt]) }
            }
            val result = runCatching {
                val endpoint = "${serverBaseUrl.trimEnd('/')}/api/media/upload"
                val conn = TlsPinningHelper.openSecureConnection(endpoint, readTimeoutMs = 60_000)
                attachAuthHeader(conn)
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setChunkedStreamingMode(CHUNK_SIZE)
                conn.setRequestProperty("Content-Type", "application/octet-stream")

                conn.outputStream.use { out ->
                    var offset = 0
                    while (offset < cipherBytes.size) {
                        if (isCancelled(messageId)) return@runCatching null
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
                if (messageId.isNotBlank()) clearCheckpoint(messageId)

                EncryptedMediaDescriptor(
                    mediaId = mediaId,
                    keyBase64 = keyB64,
                    ivBase64 = ivB64,
                    sizeBytes = plainBytes.size.toLong()
                )
            }.onFailure {
                Log.w(TAG, "Chunked media upload attempt ${attempt + 1} failed: ${it.message}")
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    private fun uploadResumableCiphertext(
        serverBaseUrl: String,
        cipherBytes: ByteArray,
        plainSizeBytes: Long,
        keyB64: String,
        ivB64: String,
        messageId: String,
        onProgress: (Int) -> Unit,
        onPausedOffline: (Int) -> Unit
    ): EncryptedMediaDescriptor? {
        val base = serverBaseUrl.trimEnd('/')
        // Step A: Init resumable session
        val initResult = runCatching {
            val conn = TlsPinningHelper.openSecureConnection("$base/api/media/resumable/init", readTimeoutMs = 20_000)
            attachAuthHeader(conn)
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use {
                it.write("""{"totalBytes":${cipherBytes.size}}""".toByteArray(Charsets.UTF_8))
            }
            if (conn.responseCode == 404) return@runCatching "UNSUPPORTED"
            if (conn.responseCode !in 200..299) return@runCatching null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            json.optString("uploadId").takeIf { it.isNotBlank() }
        }.getOrNull()

        if (initResult == null || initResult == "UNSUPPORTED") return null
        val uploadId = initResult
        var offset = 0
        var consecutiveFailures = 0

        // Step B: Stream 192KB resumable parts; on network drop, preserve exact offset and wait/resume!
        while (offset < cipherBytes.size) {
            if (isCancelled(messageId)) {
                clearCheckpoint(messageId)
                return null
            }
            val partLen = minOf(RESUMABLE_PART_SIZE, cipherBytes.size - offset)
            val partOk = runCatching {
                val conn = TlsPinningHelper.openSecureConnection("$base/api/media/resumable/$uploadId", readTimeoutMs = 30_000)
                attachAuthHeader(conn)
                conn.requestMethod = "PATCH"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/octet-stream")
                conn.setRequestProperty("X-Upload-Offset", offset.toString())
                conn.setFixedLengthStreamingMode(partLen)
                conn.outputStream.use { out ->
                    out.write(cipherBytes, offset, partLen)
                    out.flush()
                }
                when (conn.responseCode) {
                    in 200..299 -> {
                        val resp = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        offset = resp.optInt("offset", offset + partLen)
                        true
                    }
                    409 -> {
                        // Sync exact server offset on mismatch so we resume seamlessly
                        val err = runCatching { JSONObject(conn.errorStream.bufferedReader().use { it.readText() }) }.getOrNull()
                        val serverOffset = err?.optInt("offset", -1) ?: -1
                        if (serverOffset in 0..cipherBytes.size) {
                            offset = serverOffset
                            true
                        } else false
                    }
                    else -> false
                }
            }.getOrDefault(false)

            if (partOk) {
                consecutiveFailures = 0
                val pct = ((offset * 100L) / cipherBytes.size).toInt().coerceIn(1, 99)
                if (messageId.isNotBlank()) {
                    checkpoints[messageId] = UploadCheckpoint(
                        messageId = messageId,
                        uploadId = uploadId,
                        uploadedBytes = offset,
                        totalBytes = cipherBytes.size,
                        percent = pct,
                        isPausedOffline = false
                    )
                    saveCheckpointsToDisk()
                }
                onProgress(pct)
            } else {
                consecutiveFailures++
                val pct = ((offset * 100L) / cipherBytes.size).toInt().coerceIn(0, 99)
                if (messageId.isNotBlank()) {
                    checkpoints[messageId] = UploadCheckpoint(
                        messageId = messageId,
                        uploadId = uploadId,
                        uploadedBytes = offset,
                        totalBytes = cipherBytes.size,
                        percent = pct,
                        isPausedOffline = true
                    )
                }
                onPausedOffline(pct)
                // Keep waiting & resuming cleanly across network drops (up to 40 retries ~ 3 minutes)
                if (consecutiveFailures > 40) return null
                val waitMs = (consecutiveFailures * 1500L).coerceAtMost(5000L)
                runCatching { Thread.sleep(waitMs) }
                // Query server status to verify exact offset before resuming
                runCatching {
                    val statusConn = TlsPinningHelper.openSecureConnection("$base/api/media/resumable/$uploadId/status", readTimeoutMs = 10_000)
                    attachAuthHeader(statusConn)
                    statusConn.requestMethod = "GET"
                    if (statusConn.responseCode in 200..299) {
                        val st = JSONObject(statusConn.inputStream.bufferedReader().use { it.readText() })
                        val serverOffset = st.optInt("offset", offset)
                        if (serverOffset in 0..cipherBytes.size) offset = serverOffset
                    }
                }
            }
        }

        // Step C: Complete upload -> obtain final mediaId
        val finalMediaId = runCatching {
            val conn = TlsPinningHelper.openSecureConnection("$base/api/media/resumable/$uploadId/complete", readTimeoutMs = 20_000)
            attachAuthHeader(conn)
            conn.requestMethod = "POST"
            if (conn.responseCode !in 200..299) return@runCatching null
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            json.optString("mediaId").takeIf { it.isNotBlank() }
        }.getOrNull() ?: return null

        onProgress(100)
        if (messageId.isNotBlank()) clearCheckpoint(messageId)
        return EncryptedMediaDescriptor(
            mediaId = finalMediaId,
            keyBase64 = keyB64,
            ivBase64 = ivB64,
            sizeBytes = plainSizeBytes
        )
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
            attachAuthHeader(conn)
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

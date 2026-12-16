package com.example.webrtccall.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.webrtccall.service.AppConnectionManager
import java.io.File

/**
 * Stores voice notes and images as individual AndroidKeyStore-encrypted files
 * under `filesDir/wasl_media/` instead of bloating SharedPreferences XML.
 * Prevents OutOfMemoryError and ANR on low-end devices.
 */
object EncryptedMediaStore {

    const val FILE_REF_PREFIX = "FILE:"
    private const val MEDIA_DIR = "wasl_media"
    private const val TAG = "EncryptedMediaStore"

    fun saveBase64AsEncryptedFile(context: Context, mediaId: String, base64Payload: String): String {
        return runCatching {
            val rawBytes = Base64.decode(base64Payload, Base64.NO_WRAP)
            val encrypted = AppConnectionManager.getCrypto(context).encryptLocalBytes(rawBytes)
            val dir = File(context.filesDir, MEDIA_DIR).apply { if (!exists()) mkdirs() }
            val safeName = mediaId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            File(dir, "$safeName.enc").writeBytes(encrypted)
            "$FILE_REF_PREFIX$safeName"
        }.onFailure {
            Log.e(TAG, "Failed to save encrypted media file", it)
        }.getOrDefault(base64Payload)
    }

    fun readDecryptedBytes(context: Context, storedRef: String): ByteArray? {
        return runCatching {
            if (storedRef.startsWith(FILE_REF_PREFIX)) {
                val safeName = storedRef.removePrefix(FILE_REF_PREFIX)
                val file = File(File(context.filesDir, MEDIA_DIR), "$safeName.enc")
                if (!file.exists()) return null
                AppConnectionManager.getCrypto(context).decryptLocalBytes(file.readBytes())
            } else {
                Base64.decode(storedRef, Base64.NO_WRAP)
            }
        }.onFailure {
            Log.e(TAG, "Failed to read encrypted media", it)
        }.getOrNull()
    }

    fun deleteIfFileRef(context: Context, storedRef: String) {
        if (!storedRef.startsWith(FILE_REF_PREFIX)) return
        runCatching {
            val safeName = storedRef.removePrefix(FILE_REF_PREFIX)
            File(File(context.filesDir, MEDIA_DIR), "$safeName.enc").delete()
        }
    }
}

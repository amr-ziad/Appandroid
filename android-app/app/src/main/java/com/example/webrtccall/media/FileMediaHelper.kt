package com.example.webrtccall.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.webrtccall.data.EncryptedMediaStore
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class DocumentMeta(
    val name: String,
    val mime: String,
    val sizeBytes: Long,
    val storedRef: String
)

/**
 * Helper for reading, encrypting, and opening shared documents (PDF, DOCX, ZIP, etc.)
 * Payload wire format (inside E2EE envelope): JSON { name, mime, size, dataB64 }
 * Local storage format in DirectMessage.text: DOC|<name>|<mime>|<size>|<storedRef>
 */
object FileMediaHelper {

    private const val MAX_FILE_BYTES = 25_000_000 // 25 MB max with Resumable Chunked Upload

    fun formatSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        bytes >= 1024 -> "${bytes / 1024} KB"
        bytes > 0 -> "$bytes B"
        else -> ""
    }

    fun inspectUriMeta(context: Context, uri: Uri, fallbackName: String = "ملف"): Pair<String, Long> {
        var displayName = fallbackName
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: displayName
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }
        }
        return displayName to sizeBytes
    }

    fun extractVideoThumbnail(context: Context, uri: Uri): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val frame = retriever.getFrameAtTime(0)
        retriever.release()
        frame
    }.getOrNull()

    fun readUriAsWirePayload(context: Context, uri: Uri): Pair<String, DocumentMeta>? {
        val resolver = context.contentResolver
        var displayName = "document"
        var sizeBytes = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = c.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: displayName
                if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
            }
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) return null
        val actualSize = if (sizeBytes > 0L) sizeBytes else bytes.size.toLong()
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val dataB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

        val wireJson = JSONObject().apply {
            put("name", displayName.replace("|", "_"))
            put("mime", mime)
            put("size", actualSize)
            put("data", dataB64)
        }.toString()

        return wireJson to DocumentMeta(displayName.replace("|", "_"), mime, actualSize, "")
    }

    fun persistIncomingWirePayload(context: Context, msgId: String, wireJson: String): String {
        return runCatching {
            val obj = JSONObject(wireJson)
            val name = obj.optString("name", "document").replace("|", "_")
            val mime = obj.optString("mime", "application/octet-stream")
            val size = obj.optLong("size", 0L)
            val dataB64 = obj.optString("data", "")
            val storedRef = EncryptedMediaStore.saveBase64AsEncryptedFile(context, "doc_$msgId", dataB64)
            encodeLocalRef(name, mime, size, storedRef)
        }.getOrDefault(wireJson)
    }

    fun encodeLocalRef(name: String, mime: String, sizeBytes: Long, storedRef: String): String =
        "DOC|${name.replace("|", "_")}|$mime|$sizeBytes|$storedRef"

    fun parseLocalRef(text: String): DocumentMeta? {
        if (!text.startsWith("DOC|")) return null
        val parts = text.split("|", limit = 5)
        if (parts.size < 5) return null
        return DocumentMeta(
            name = parts[1],
            mime = parts[2],
            sizeBytes = parts[3].toLongOrNull() ?: 0L,
            storedRef = parts[4]
        )
    }

    fun openDocument(context: Context, localText: String): Boolean {
        val meta = parseLocalRef(localText) ?: return false
        val bytes = EncryptedMediaStore.readDecryptedBytes(context, meta.storedRef) ?: return false
        return runCatching {
            val dir = File(context.cacheDir, "shared_docs").apply { mkdirs() }
            val safeName = meta.name.replace(Regex("[^a-zA-Z0-9._\\-\\u0600-\\u06FF ]"), "_")
            val outFile = File(dir, safeName.ifBlank { "file.bin" })
            outFile.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, meta.mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "فتح الملف باستخدام"))
            true
        }.getOrDefault(false)
    }
}

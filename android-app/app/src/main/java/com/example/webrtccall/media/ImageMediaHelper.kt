package com.example.webrtccall.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.LruCache
import com.example.webrtccall.data.EncryptedMediaStore
import java.io.ByteArrayOutputStream

/**
 * Compresses selected gallery images into compact WebP Base64 payloads
 * (25-35% smaller than JPEG for slow networks) before Per-Device E2EE encryption,
 * and caches decoded Bitmaps in a 16MB LruCache to prevent scroll jank.
 */
object ImageMediaHelper {

    // Dynamically scale cache for low-RAM older devices (4MB..16MB) to prevent OOM
    private val cacheSizeBytes: Int = minOf(
        16 * 1024 * 1024,
        (Runtime.getRuntime().maxMemory() / 10L).toInt()
    ).coerceAtLeast(4 * 1024 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun compressUriToBase64(context: Context, uri: Uri, maxDim: Int = 720): String? {
        return runCatching {
            // Pass 1: Read bounds only (0 bytes pixel allocation — prevents OOM on 12MP-50MP photos on J6/low-RAM)
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            var sampleSize = 1
            if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                var w = boundsOpts.outWidth
                var h = boundsOpts.outHeight
                while (w / 2 >= maxDim && h / 2 >= maxDim) {
                    w /= 2
                    h /= 2
                    sampleSize *= 2
                }
            }
            // Pass 2: Decode already downsampled bitmap (80-90% less peak RAM + 3-5x faster!)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val original = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val ratio = minOf(
                maxDim.toFloat() / original.width.coerceAtLeast(1),
                maxDim.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }

            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(format, 70, baos)
            if (scaled !== original) scaled.recycle()
            original.recycle()

            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun compressBitmapToBase64(bitmap: Bitmap, maxDim: Int = 720): String? {
        return runCatching {
            val ratio = minOf(
                maxDim.toFloat() / bitmap.width.coerceAtLeast(1),
                maxDim.toFloat() / bitmap.height.coerceAtLeast(1),
                1f
            )
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(format, 75, baos)
            if (scaled !== bitmap) scaled.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decodeMediaToBitmap(context: Context, cacheKey: String, storedRef: String): Bitmap? {
        bitmapCache.get(cacheKey)?.let { return it }
        return runCatching {
            val bytes = EncryptedMediaStore.readDecryptedBytes(context, storedRef) ?: return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { bmp ->
                bitmapCache.put(cacheKey, bmp)
            }
        }.getOrNull()
    }

    fun decodeUriBitmap(context: Context, uri: Uri, maxDim: Int = 1080): Bitmap? {
        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val original = BitmapFactory.decodeStream(input)
            input.close()
            if (original == null) return null
            val ratio = minOf(
                maxDim.toFloat() / original.width.coerceAtLeast(1),
                maxDim.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            if (ratio < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                original.recycle()
                scaled
            } else {
                original
            }
        }.getOrNull()
    }

    /**
     * Rotates and optionally center-crops a bitmap to a preset aspect ratio (e.g. 1f, 4f/3f, 16f/9f).
     */
    fun applyRotationAndCrop(source: Bitmap, rotationDegrees: Int, targetAspectRatio: Float?): Bitmap {
        val rotated = if (rotationDegrees % 360 != 0) {
            val matrix = Matrix().apply { postRotate((rotationDegrees % 360).toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }
        if (targetAspectRatio == null || targetAspectRatio <= 0f) return rotated
        val w = rotated.width
        val h = rotated.height
        val currentRatio = w.toFloat() / h.toFloat().coerceAtLeast(1f)
        val (cropW, cropH) = if (currentRatio > targetAspectRatio) {
            (h * targetAspectRatio).toInt().coerceIn(1, w) to h
        } else {
            w to (w / targetAspectRatio).toInt().coerceIn(1, h)
        }
        val x = ((w - cropW) / 2).coerceAtLeast(0)
        val y = ((h - cropH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(rotated, x, y, cropW, cropH)
        if (rotated !== source) rotated.recycle()
        return cropped
    }

    fun compressBitmapWithQuality(bitmap: Bitmap, maxDim: Int = 720, quality: Int = 75): String? {
        return runCatching {
            val ratio = minOf(
                maxDim.toFloat() / bitmap.width.coerceAtLeast(1),
                maxDim.toFloat() / bitmap.height.coerceAtLeast(1),
                1f
            )
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(format, quality.coerceIn(30, 95), baos)
            if (scaled !== bitmap) scaled.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, title: String = "Wasl_${System.currentTimeMillis()}"): Boolean {
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$title.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Wasl")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            true
        }.getOrDefault(false)
    }
}

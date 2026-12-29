package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

sealed class ThumbnailState {
    data class Ready(val bitmap: Bitmap) : ThumbnailState()
    data object Encrypted : ThumbnailState()
    data object Unavailable : ThumbnailState()
}

/**
 * Memory + disk thumbnail cache stored under filesDir/thumbnails/ (excluded from Android backup).
 *
 * SECURITY RULE: Never generates or caches thumbnails for password-protected PDFs.
 * Encrypted PDFs immediately return ThumbnailState.Encrypted so the UI shows a lock icon.
 */
class ThumbnailCache(private val context: Context) {

    private val thumbDir: File
        get() = File(context.filesDir, "thumbnails").apply { if (!exists()) mkdirs() }

    private val memoryCache = object : LruCache<String, Bitmap>(6 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val encryptedKeys = LinkedHashSet<String>()
    private val renderPermits = Semaphore(2)

    suspend fun getThumbnail(
        uriString: String,
        lastModifiedMs: Long,
        knownEncrypted: Boolean
    ): ThumbnailState = withContext(Dispatchers.IO) {
        val key = cacheKey(uriString, lastModifiedMs)

        // Never generate or serve cached thumbnails for encrypted PDFs
        if (knownEncrypted || synchronized(encryptedKeys) { encryptedKeys.contains(key) }) {
            deleteDiskThumbnail(key)
            synchronized(memoryCache) { memoryCache.remove(key) }
            return@withContext ThumbnailState.Encrypted
        }

        synchronized(memoryCache) {
            memoryCache.get(key)?.let { return@withContext ThumbnailState.Ready(it) }
        }

        renderPermits.withPermit {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
                ?: return@withPermit ThumbnailState.Unavailable

            // Double-check encryption before serving disk cache or rendering
            val encrypted = PdfEngine.isPdfEncryptedQuick(context, uri)
            if (encrypted) {
                synchronized(encryptedKeys) { encryptedKeys.add(key) }
                deleteDiskThumbnail(key)
                return@withPermit ThumbnailState.Encrypted
            }

            // Serve from disk cache only after verifying not encrypted
            val diskFile = File(thumbDir, "$key.jpg")
            if (diskFile.exists() && diskFile.length() > 0L) {
                val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                if (decoded != null) {
                    synchronized(memoryCache) { memoryCache.put(key, decoded) }
                    return@withPermit ThumbnailState.Ready(decoded)
                }
            }

            val bitmap = renderFirstPageThumbnail(uri)
                ?: return@withPermit ThumbnailState.Unavailable

            // Persist thumbnail to filesDir/thumbnails (excluded from backup)
            runCatching {
                FileOutputStream(diskFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    out.flush()
                }
            }
            synchronized(memoryCache) { memoryCache.put(key, bitmap) }
            ThumbnailState.Ready(bitmap)
        }
    }

    fun remove(uriString: String, lastModifiedMs: Long) {
        val key = cacheKey(uriString, lastModifiedMs)
        synchronized(memoryCache) { memoryCache.remove(key) }
        synchronized(encryptedKeys) { encryptedKeys.remove(key) }
        deleteDiskThumbnail(key)
    }

    private fun deleteDiskThumbnail(key: String) {
        val f = File(thumbDir, "$key.jpg")
        if (f.exists()) f.delete()
    }

    private fun renderFirstPageThumbnail(uri: Uri): Bitmap? {
        return runCatching {
            val pfd: ParcelFileDescriptor = when (uri.scheme) {
                "file" -> ParcelFileDescriptor.open(
                    File(uri.path ?: return null),
                    ParcelFileDescriptor.MODE_READ_ONLY
                )
                else -> context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            }
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val targetWidth = 220
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val targetHeight = (targetWidth * aspect).toInt().coerceIn(120, 340)
                        val bitmap = Bitmap.createBitmap(
                            targetWidth,
                            targetHeight,
                            Bitmap.Config.ARGB_8888
                        )
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        }.getOrNull()
    }

    private fun cacheKey(uriString: String, lastModifiedMs: Long): String {
        val raw = "$uriString|$lastModifiedMs"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}

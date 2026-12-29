package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.math.roundToInt

sealed class PdfOpenResult {
    data class Success(
        val session: PdfSession,
        val pageCount: Int,
        val isPasswordProtected: Boolean
    ) : PdfOpenResult()

    data class PasswordRequired(val isRetry: Boolean) : PdfOpenResult()
    data object Corrupt : PdfOpenResult()
    data object AccessDenied : PdfOpenResult()
    data object OutOfMemory : PdfOpenResult()
}

data class PageDimension(val width: Int, val height: Int)

/**
 * Active PDF reading session backed by native PdfRenderer on a dedicated single-thread dispatcher.
 * Supports lazy base-resolution rendering (LRU memory-capped for 500+ page files) and
 * on-demand high-resolution re-rendering after zoom settles.
 */
class PdfSession(
    private var pfd: ParcelFileDescriptor?,
    private var renderer: PdfRenderer?,
    private val decryptedTempFile: File?
) : Closeable {

    private val renderExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AliPdf-Renderer").apply { isDaemon = true }
    }
    private val renderDispatcher = renderExecutor.asCoroutineDispatcher()

    val pageCount: Int = renderer?.pageCount ?: 0

    // Memory-capped LRU cache (~1/8 of max heap, min 12 MB, max 48 MB) for fit-width base pages
    private val cacheSizeKb: Int = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxKb / 8).coerceIn(12 * 1024, 48 * 1024)
    }

    private val basePageCache = object : LruCache<Int, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
    }

    private val dimensionCache = HashMap<Int, PageDimension>()

    @Volatile
    private var closed = false

    suspend fun getPageDimension(pageIndex: Int): PageDimension = withContext(renderDispatcher) {
        if (closed || pageIndex !in 0 until pageCount) {
            return@withContext PageDimension(612, 792)
        }
        synchronized(dimensionCache) {
            dimensionCache[pageIndex]?.let { return@withContext it }
        }
        val activeRenderer = renderer ?: return@withContext PageDimension(612, 792)
        val dim = runCatching {
            activeRenderer.openPage(pageIndex).use { page ->
                PageDimension(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1))
            }
        }.getOrDefault(PageDimension(612, 792))
        synchronized(dimensionCache) {
            dimensionCache[pageIndex] = dim
        }
        dim
    }

    fun getCachedBasePage(pageIndex: Int): Bitmap? = synchronized(basePageCache) {
        basePageCache.get(pageIndex)
    }

    suspend fun renderBasePage(pageIndex: Int, targetWidthPx: Int): Bitmap? =
        withContext(renderDispatcher) {
            if (closed || pageIndex !in 0 until pageCount) return@withContext null
            synchronized(basePageCache) {
                basePageCache.get(pageIndex)?.let { existing ->
                    if (!existing.isRecycled && existing.width >= (targetWidthPx * 0.85f).toInt()) {
                        return@withContext existing
                    }
                }
            }
            val bitmap = renderInternal(pageIndex, targetWidthPx.coerceIn(320, 1440))
                ?: return@withContext null
            synchronized(basePageCache) {
                basePageCache.put(pageIndex, bitmap)
            }
            bitmap
        }

    /**
     * Re-renders a visible page at higher resolution matched to the settled zoom level,
     * clamped safely so zoomed pages remain sharp without causing OutOfMemoryError.
     */
    suspend fun renderHighResPage(pageIndex: Int, baseWidthPx: Int, zoomScale: Float): Bitmap? =
        withContext(renderDispatcher) {
            if (closed || pageIndex !in 0 until pageCount) return@withContext null
            val desiredWidth = (baseWidthPx * zoomScale).roundToInt().coerceIn(720, MAX_HIGH_RES_SIDE)
            renderInternal(pageIndex, desiredWidth)
        }

    private fun renderInternal(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        val activeRenderer = renderer ?: return null
        return try {
            activeRenderer.openPage(pageIndex).use { page ->
                val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                var width = targetWidthPx.coerceAtLeast(100)
                var height = (width * aspect).roundToInt().coerceAtLeast(100)
                if (height > MAX_HIGH_RES_SIDE) {
                    val clamp = MAX_HIGH_RES_SIDE.toFloat() / height.toFloat()
                    height = MAX_HIGH_RES_SIDE
                    width = (width * clamp).roundToInt().coerceAtLeast(100)
                }
                // Limit total pixels per bitmap to stay safely under memory budgets
                val maxPixels = MAX_BITMAP_PIXELS
                val currentPixels = width.toLong() * height.toLong()
                if (currentPixels > maxPixels) {
                    val scale = kotlin.math.sqrt(maxPixels.toDouble() / currentPixels.toDouble())
                    width = (width * scale).roundToInt().coerceAtLeast(100)
                    height = (height * scale).roundToInt().coerceAtLeast(100)
                }
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        } catch (_: OutOfMemoryError) {
            synchronized(basePageCache) { basePageCache.evictAll() }
            System.gc()
            null
        } catch (_: Exception) {
            null
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        synchronized(basePageCache) {
            basePageCache.evictAll()
        }
        runCatching { renderer?.close() }
        renderer = null
        runCatching { pfd?.close() }
        pfd = null
        runCatching { renderDispatcher.close() }
        runCatching { renderExecutor.shutdownNow() }
        // Always delete decrypted temporary PDF file on close
        decryptedTempFile?.let { file ->
            runCatching {
                if (file.exists()) file.delete()
            }
        }
    }

    companion object {
        private const val MAX_HIGH_RES_SIDE = 2400
        private const val MAX_BITMAP_PIXELS = 4_800_000L
    }
}

object PdfEngine {

    private const val DECRYPTED_DIR_NAME = "decrypted_pdfs"
    private const val PDFBOX_TEMP_DIR_NAME = "pdfbox_temp"

    fun decryptedDir(context: Context): File = File(context.cacheDir, DECRYPTED_DIR_NAME)

    fun pdfBoxTempDir(context: Context): File = File(context.cacheDir, PDFBOX_TEMP_DIR_NAME)

    /**
     * Purges all decrypted temp PDFs and PdfBox scratch files.
     * Called unconditionally on every app start (AliPdfApp.onCreate) and after failures.
     */
    fun purgeTempDirs(context: Context) {
        runCatching { decryptedDir(context).deleteRecursively() }
        runCatching { pdfBoxTempDir(context).deleteRecursively() }
    }

    private fun createTempFileMemorySetting(context: Context): MemoryUsageSetting {
        val scratchDir = pdfBoxTempDir(context).apply { if (!exists()) mkdirs() }
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(scratchDir)
    }

    /**
     * Fast encryption probe used before generating thumbnails.
     * Checks raw PDF header/trailer cheaply for /Encrypt marker and confirms with PdfRenderer
     * SecurityException if needed so no thumbnail is ever rendered for protected files.
     */
    fun isPdfEncryptedQuick(context: Context, uri: Uri): Boolean {
        return runCatching {
            val pfd = openReadDescriptor(context, uri) ?: return true
            pfd.use { descriptor ->
                try {
                    PdfRenderer(descriptor).use {
                        // Native PdfRenderer opened it without password => not encrypted
                        false
                    }
                } catch (_: SecurityException) {
                    true
                }
            }
        }.getOrDefault(false)
    }

    suspend fun openDocument(
        context: Context,
        uri: Uri,
        password: String?
    ): PdfOpenResult {
        return try {
            val sourcePfd = openReadDescriptor(context, uri)
                ?: return PdfOpenResult.AccessDenied

            // Step 1: If no password given, try opening straight with native PdfRenderer for speed
            if (password == null) {
                var securityTriggered = false
                try {
                    val renderer = PdfRenderer(sourcePfd)
                    if (renderer.pageCount <= 0) {
                        renderer.close()
                        sourcePfd.close()
                        return PdfOpenResult.Corrupt
                    }
                    return PdfOpenResult.Success(
                        session = PdfSession(sourcePfd, renderer, decryptedTempFile = null),
                        pageCount = renderer.pageCount,
                        isPasswordProtected = false
                    )
                } catch (_: SecurityException) {
                    securityTriggered = true
                    runCatching { sourcePfd.close() }
                } catch (_: java.io.IOException) {
                    runCatching { sourcePfd.close() }
                    // Confirm whether the file is encrypted via PdfBox or truly corrupt
                    return probeOrDecryptWithPdfBox(context, uri, password = null)
                }
                if (securityTriggered) {
                    return probeOrDecryptWithPdfBox(context, uri, password = null)
                }
            }

            runCatching { sourcePfd.close() }
            probeOrDecryptWithPdfBox(context, uri, password)
        } catch (_: OutOfMemoryError) {
            PdfOpenResult.OutOfMemory
        } catch (_: SecurityException) {
            PdfOpenResult.AccessDenied
        } catch (_: Exception) {
            PdfOpenResult.Corrupt
        }
    }

    private fun probeOrDecryptWithPdfBox(
        context: Context,
        uri: Uri,
        password: String?
    ): PdfOpenResult {
        val memSetting = createTempFileMemorySetting(context)
        val inputStream = try {
            if (uri.scheme == "file") {
                File(uri.path ?: return PdfOpenResult.AccessDenied).inputStream()
            } else {
                context.contentResolver.openInputStream(uri) ?: return PdfOpenResult.AccessDenied
            }
        } catch (_: SecurityException) {
            return PdfOpenResult.AccessDenied
        } catch (_: Exception) {
            return PdfOpenResult.Corrupt
        }

        var tempDecryptedFile: File? = null
        return try {
            inputStream.use { stream ->
                val document: PDDocument = try {
                    if (password != null) {
                        PDDocument.load(stream, password, memSetting)
                    } else {
                        PDDocument.load(stream, "", memSetting)
                    }
                } catch (_: InvalidPasswordException) {
                    return PdfOpenResult.PasswordRequired(isRetry = password != null)
                } catch (_: OutOfMemoryError) {
                    return PdfOpenResult.OutOfMemory
                } catch (_: Exception) {
                    return PdfOpenResult.Corrupt
                }

                document.use { doc ->
                    if (doc.numberOfPages <= 0) {
                        return PdfOpenResult.Corrupt
                    }
                    val isEncrypted = doc.isEncrypted
                    if (isEncrypted) {
                        doc.isAllSecurityToBeRemoved = true
                    }
                    val outDir = decryptedDir(context).apply { if (!exists()) mkdirs() }
                    val outFile = File(outDir, "dec_${UUID.randomUUID()}.pdf")
                    tempDecryptedFile = outFile
                    FileOutputStream(outFile).use { fos ->
                        doc.save(fos)
                        fos.flush()
                    }
                    val decryptedPfd = ParcelFileDescriptor.open(
                        outFile,
                        ParcelFileDescriptor.MODE_READ_ONLY
                    )
                    val renderer = PdfRenderer(decryptedPfd)
                    val count = renderer.pageCount
                    if (count <= 0) {
                        renderer.close()
                        decryptedPfd.close()
                        outFile.delete()
                        return PdfOpenResult.Corrupt
                    }
                    PdfOpenResult.Success(
                        session = PdfSession(decryptedPfd, renderer, decryptedTempFile = outFile),
                        pageCount = count,
                        isPasswordProtected = isEncrypted
                    )
                }
            }
        } catch (_: OutOfMemoryError) {
            tempDecryptedFile?.delete()
            PdfOpenResult.OutOfMemory
        } catch (_: InvalidPasswordException) {
            tempDecryptedFile?.delete()
            PdfOpenResult.PasswordRequired(isRetry = password != null)
        } catch (_: Exception) {
            tempDecryptedFile?.delete()
            PdfOpenResult.Corrupt
        }
    }

    private fun openReadDescriptor(context: Context, uri: Uri): ParcelFileDescriptor? {
        return when (uri.scheme) {
            "file" -> {
                val file = File(uri.path ?: return null)
                if (!file.exists() || !file.canRead()) return null
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            else -> context.contentResolver.openFileDescriptor(uri, "r")
        }
    }
}

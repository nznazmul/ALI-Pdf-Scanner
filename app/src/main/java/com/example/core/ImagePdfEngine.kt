package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.example.data.PdfDocumentItem
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min

enum class ScanFilter { ORIGINAL, ENHANCED, GRAYSCALE, BLACK_AND_WHITE }

enum class ImagePdfPageSize { A4, LETTER, FIT_IMAGE }

enum class ImagePdfQuality(val maxSidePx: Int, val jpegQuality: Int) {
    HIGH(2200, 90),
    BALANCED(1650, 78),
    COMPACT(1200, 64)
}

data class NormalizedCrop(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFullFrame: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f

    fun clamped(): NormalizedCrop {
        val l = left.coerceIn(0f, 0.8f)
        val t = top.coerceIn(0f, 0.8f)
        val r = right.coerceIn(l + 0.15f, 1f)
        val b = bottom.coerceIn(t + 0.15f, 1f)
        return NormalizedCrop(l, t, r, b)
    }
}

data class ImagePdfPageInput(
    val uriString: String,
    val rotationDegrees: Int = 0,
    val filter: ScanFilter = ScanFilter.ORIGINAL,
    val crop: NormalizedCrop = NormalizedCrop()
)

sealed interface PdfBuildResult {
    data class Success(val document: PdfDocumentItem) : PdfBuildResult
    data object NoValidImages : PdfBuildResult
    data object OutOfMemory : PdfBuildResult
    data object Failed : PdfBuildResult
}

/**
 * Memory-safe image-to-PDF and OCR-text-to-PDF builder using PdfBox-Android
 * with `MemoryUsageSetting.setupTempFileOnly()` and strict temp-file cleanup.
 */
object ImagePdfEngine {

    private fun createTempMemorySetting(context: Context): MemoryUsageSetting {
        val scratchDir = PdfEngine.pdfBoxTempDir(context).apply { if (!exists()) mkdirs() }
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(scratchDir)
    }

    fun openImageStream(context: Context, uri: Uri): java.io.InputStream? {
        return when (uri.scheme) {
            "file" -> File(uri.path ?: return null).takeIf { it.exists() && it.canRead() }?.inputStream()
            else -> context.contentResolver.openInputStream(uri)
        }
    }

    fun readExifRotation(context: Context, uri: Uri): Int {
        return runCatching {
            openImageStream(context, uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    /**
     * Decodes a memory-safe, EXIF-rotated bitmap scaled so its longest side stays near [maxSidePx].
     */
    fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        maxSidePx: Int,
        extraRotationDegrees: Int = 0
    ): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openImageStream(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return null

            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            val longest = max(rawW, rawH)
            while ((longest / sampleSize) > maxSidePx * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = openImageStream(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            // Scale precisely down if still larger than maxSidePx
            val currentMax = max(rawBitmap.width, rawBitmap.height)
            val scaledBitmap = if (currentMax > maxSidePx) {
                val ratio = maxSidePx.toFloat() / currentMax.toFloat()
                val targetW = (rawBitmap.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (rawBitmap.height * ratio).toInt().coerceAtLeast(1)
                val out = Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
                if (out !== rawBitmap) rawBitmap.recycle()
                out
            } else {
                rawBitmap
            }

            val totalRotation = (readExifRotation(context, uri) + extraRotationDegrees) % 360
            if (totalRotation == 0) {
                scaledBitmap
            } else {
                val matrix = Matrix().apply { postRotate(totalRotation.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    scaledBitmap, 0, 0, scaledBitmap.width, scaledBitmap.height, matrix, true
                )
                if (rotated !== scaledBitmap) scaledBitmap.recycle()
                rotated
            }
        } catch (_: OutOfMemoryError) {
            System.gc()
            null
        } catch (_: Exception) {
            null
        }
    }

    fun applyCropAndFilter(
        source: Bitmap,
        crop: NormalizedCrop,
        filter: ScanFilter
    ): Bitmap {
        val c = crop.clamped()
        val cropped = if (c.isFullFrame) {
            source
        } else {
            val x = (c.left * source.width).toInt().coerceIn(0, source.width - 1)
            val y = (c.top * source.height).toInt().coerceIn(0, source.height - 1)
            val w = ((c.right - c.left) * source.width).toInt().coerceIn(1, source.width - x)
            val h = ((c.bottom - c.top) * source.height).toInt().coerceIn(1, source.height - y)
            val out = Bitmap.createBitmap(source, x, y, w, h)
            out
        }

        if (filter == ScanFilter.ORIGINAL) return cropped

        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val matrix = when (filter) {
            ScanFilter.ORIGINAL -> ColorMatrix()
            ScanFilter.ENHANCED -> {
                // Boost contrast and slightly brighten paper background
                val contrast = 1.28f
                val translate = (-0.5f * contrast + 0.5f) * 255f + 16f
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            ScanFilter.GRAYSCALE -> {
                ColorMatrix().apply { setSaturation(0f) }
            }
            ScanFilter.BLACK_AND_WHITE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 2.6f
                val translate = (-0.5f * contrast + 0.5f) * 255f + 22f
                val highContrast = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                gray.postConcat(highContrast)
                gray
            }
        }
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        if (cropped !== source) cropped.recycle()
        return out
    }

    /**
     * Flattens transparency onto white and compresses bitmap as JPEG bytes for compact PDF embedding.
     */
    fun bitmapToJpegBytes(bitmap: Bitmap, jpegQuality: Int): ByteArray {
        val whiteBacked = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(whiteBacked)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        val out = ByteArrayOutputStream()
        whiteBacked.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(40, 95), out)
        whiteBacked.recycle()
        return out.toByteArray()
    }

    suspend fun buildPdfFromImages(
        context: Context,
        pages: List<ImagePdfPageInput>,
        outputBaseName: String,
        pageSize: ImagePdfPageSize = ImagePdfPageSize.A4,
        quality: ImagePdfQuality = ImagePdfQuality.BALANCED,
        isScanned: Boolean = true,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): PdfBuildResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext PdfBuildResult.NoValidImages

        val workDir = File(PdfEngine.decryptedDir(context), "imgpdf_${UUID.randomUUID()}").apply { mkdirs() }
        val tempPdf = File(workDir, "out.pdf")
        val memSetting = createTempMemorySetting(context)

        try {
            PDDocument(memSetting).use { doc ->
                var addedPages = 0
                pages.forEachIndexed { idx, input ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, pages.size)

                    val uri = runCatching { Uri.parse(input.uriString) }.getOrNull() ?: return@forEachIndexed
                    val decoded = decodeSampledBitmap(
                        context = context,
                        uri = uri,
                        maxSidePx = quality.maxSidePx,
                        extraRotationDegrees = input.rotationDegrees
                    ) ?: return@forEachIndexed

                    val processed = applyCropAndFilter(decoded, input.crop, input.filter)
                    val jpegBytes = try {
                        bitmapToJpegBytes(processed, quality.jpegQuality)
                    } finally {
                        if (processed !== decoded) processed.recycle()
                        decoded.recycle()
                    }

                    val pdImage = JPEGFactory.createFromStream(doc, ByteArrayInputStream(jpegBytes))
                    val imgW = pdImage.width.toFloat().coerceAtLeast(1f)
                    val imgH = pdImage.height.toFloat().coerceAtLeast(1f)

                    val rect = when (pageSize) {
                        ImagePdfPageSize.A4 -> {
                            if (imgW > imgH) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                            else PDRectangle.A4
                        }
                        ImagePdfPageSize.LETTER -> {
                            if (imgW > imgH) PDRectangle(PDRectangle.LETTER.height, PDRectangle.LETTER.width)
                            else PDRectangle.LETTER
                        }
                        ImagePdfPageSize.FIT_IMAGE -> PDRectangle(imgW, imgH)
                    }

                    val page = PDPage(rect)
                    doc.addPage(page)

                    PDPageContentStream(doc, page).use { cs ->
                        if (pageSize == ImagePdfPageSize.FIT_IMAGE) {
                            cs.drawImage(pdImage, 0f, 0f, rect.width, rect.height)
                        } else {
                            val margin = 16f
                            val availW = (rect.width - margin * 2f).coerceAtLeast(1f)
                            val availH = (rect.height - margin * 2f).coerceAtLeast(1f)
                            val scale = min(availW / imgW, availH / imgH)
                            val drawW = imgW * scale
                            val drawH = imgH * scale
                            val x = (rect.width - drawW) / 2f
                            val y = (rect.height - drawH) / 2f
                            cs.drawImage(pdImage, x, y, drawW, drawH)
                        }
                    }
                    addedPages++
                }

                if (addedPages == 0) {
                    return@withContext PdfBuildResult.NoValidImages
                }

                FileOutputStream(tempPdf).use { fos ->
                    doc.save(fos)
                    fos.flush()
                }
            }

            commitTempPdf(
                context = context,
                tempPdf = tempPdf,
                outputBaseName = outputBaseName,
                pageCount = pages.size,
                isScanned = isScanned
            )
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: OutOfMemoryError) {
            PdfBuildResult.OutOfMemory
        } catch (_: Exception) {
            PdfBuildResult.Failed
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /**
     * Saves extracted OCR text into a clean multi-page A4 PDF inside `filesDir/saved_pdfs/`.
     * Replaces any character outside WinAnsi encoding safely so PdfBox never crashes.
     */
    suspend fun buildPdfFromText(
        context: Context,
        title: String,
        bodyText: String,
        outputBaseName: String
    ): PdfBuildResult = withContext(Dispatchers.IO) {
        val cleaned = bodyText.trim()
        if (cleaned.isEmpty()) return@withContext PdfBuildResult.Failed

        val workDir = File(PdfEngine.decryptedDir(context), "ocrpdf_${UUID.randomUUID()}").apply { mkdirs() }
        val tempPdf = File(workDir, "ocr.pdf")
        val memSetting = createTempMemorySetting(context)

        try {
            val font = PDType1Font.HELVETICA
            val titleFont = PDType1Font.HELVETICA_BOLD
            val pageRect = PDRectangle.A4
            val margin = 48f
            val contentWidth = pageRect.width - margin * 2f
            val fontSize = 11f
            val lineHeight = 16f

            val safeTitle = sanitizeForWinAnsi(title.ifBlank { "Scanned Text" })
            val wrappedLines = wrapText(sanitizeForWinAnsi(cleaned), font, fontSize, contentWidth)

            var pageCount = 0
            PDDocument(memSetting).use { doc ->
                var lineIndex = 0
                var firstPage = true
                while (lineIndex < wrappedLines.size || firstPage) {
                    val page = PDPage(pageRect)
                    doc.addPage(page)
                    pageCount++
                    PDPageContentStream(doc, page).use { cs ->
                        var y = pageRect.height - margin
                        if (firstPage) {
                            cs.beginText()
                            cs.setFont(titleFont, 15f)
                            cs.newLineAtOffset(margin, y)
                            cs.showText(safeTitle)
                            cs.endText()
                            y -= 28f
                            firstPage = false
                        }
                        cs.beginText()
                        cs.setFont(font, fontSize)
                        cs.newLineAtOffset(margin, y)
                        while (lineIndex < wrappedLines.size && y >= margin + lineHeight) {
                            cs.showText(wrappedLines[lineIndex])
                            cs.newLineAtOffset(0f, -lineHeight)
                            y -= lineHeight
                            lineIndex++
                        }
                        cs.endText()
                    }
                    if (lineIndex >= wrappedLines.size) break
                }

                FileOutputStream(tempPdf).use { fos ->
                    doc.save(fos)
                    fos.flush()
                }
            }

            commitTempPdf(
                context = context,
                tempPdf = tempPdf,
                outputBaseName = outputBaseName,
                pageCount = pageCount,
                isScanned = true
            )
        } catch (_: OutOfMemoryError) {
            PdfBuildResult.OutOfMemory
        } catch (_: Exception) {
            PdfBuildResult.Failed
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    internal fun commitTempPdf(
        context: Context,
        tempPdf: File,
        outputBaseName: String,
        pageCount: Int,
        isScanned: Boolean
    ): PdfBuildResult {
        if (!tempPdf.exists() || tempPdf.length() <= 0L) {
            return PdfBuildResult.Failed
        }
        val sanitized = UriFileOps.sanitizeFileName(outputBaseName)
        val desiredName = if (sanitized.endsWith(".pdf", ignoreCase = true)) sanitized else "$sanitized.pdf"
        val destFile = ScanCoordinator.uniqueFile(UriFileOps.savedPdfsDir(context).apply { if (!exists()) mkdirs() }, desiredName)

        val moved = tempPdf.renameTo(destFile)
        if (!moved) {
            tempPdf.inputStream().use { copyIn ->
                FileOutputStream(destFile).use { fos ->
                    copyIn.copyTo(fos, bufferSize = 32 * 1024)
                    fos.flush()
                }
            }
        }

        if (!destFile.exists() || destFile.length() <= 0L) {
            destFile.delete()
            return PdfBuildResult.Failed
        }

        val resolvedPages = if (pageCount > 0) pageCount else 1
        return PdfBuildResult.Success(
            PdfDocumentItem(
                uriString = Uri.fromFile(destFile).toString(),
                displayName = destFile.name,
                sizeBytes = destFile.length(),
                lastModifiedMs = destFile.lastModified(),
                pageCount = resolvedPages,
                lastReadPage = 0,
                lastOpenedMs = 0L,
                isFavorite = false,
                isPasswordProtected = false,
                isAppManaged = true,
                canRename = true,
                canDelete = true,
                isPersistable = true,
                isScanned = isScanned
            )
        )
    }

    private fun sanitizeForWinAnsi(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch == '\n' || ch == '\r' || ch == '\t' -> sb.append(if (ch == '\t') ' ' else ch)
                ch.code in 0x20..0x7E -> sb.append(ch)
                ch.code in 0xA0..0xFF -> sb.append(ch)
                ch == '’' || ch == '‘' -> sb.append('\'')
                ch == '“' || ch == '”' -> sb.append('"')
                ch == '–' || ch == '—' -> sb.append('-')
                else -> sb.append('?')
            }
        }
        return sb.toString()
    }

    private fun wrapText(
        text: String,
        font: PDType1Font,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        val lines = mutableListOf<String>()
        val paragraphs = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        for (para in paragraphs) {
            if (para.isBlank()) {
                lines.add("")
                continue
            }
            val words = para.split(Regex("\\s+")).filter { it.isNotEmpty() }
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                val width = (font.getStringWidth(candidate) / 1000f) * fontSize
                if (width <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) lines.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) lines.add(current.toString())
        }
        return lines
    }
}

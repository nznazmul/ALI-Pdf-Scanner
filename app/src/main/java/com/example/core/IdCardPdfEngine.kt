package com.example.core

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.min

/**
 * Arranges front and back sides of an ID card cleanly onto a single printable A4 PDF page
 * with subtle hairline guide borders and balanced spacing.
 */
object IdCardPdfEngine {

    suspend fun buildIdCardPdf(
        context: Context,
        frontUriString: String,
        backUriString: String,
        outputBaseName: String,
        filter: ScanFilter = ScanFilter.ENHANCED,
        cardScaleFraction: Float = 0.62f,
        stackedVertically: Boolean = true
    ): PdfBuildResult = withContext(Dispatchers.IO) {
        val frontUri = runCatching { Uri.parse(frontUriString) }.getOrNull()
            ?: return@withContext PdfBuildResult.NoValidImages
        val backUri = runCatching { Uri.parse(backUriString) }.getOrNull()
            ?: return@withContext PdfBuildResult.NoValidImages

        val workDir = File(PdfEngine.decryptedDir(context), "idcard_${UUID.randomUUID()}").apply { mkdirs() }
        val tempPdf = File(workDir, "idcard.pdf")
        val scratchDir = PdfEngine.pdfBoxTempDir(context).apply { if (!exists()) mkdirs() }
        val memSetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(scratchDir)

        try {
            val frontRaw = ImagePdfEngine.decodeSampledBitmap(context, frontUri, maxSidePx = 1600)
                ?: return@withContext PdfBuildResult.NoValidImages
            val backRaw = ImagePdfEngine.decodeSampledBitmap(context, backUri, maxSidePx = 1600)
                ?: run {
                    frontRaw.recycle()
                    return@withContext PdfBuildResult.NoValidImages
                }

            val frontProc = ImagePdfEngine.applyCropAndFilter(frontRaw, NormalizedCrop(), filter)
            val backProc = ImagePdfEngine.applyCropAndFilter(backRaw, NormalizedCrop(), filter)
            val frontJpeg: ByteArray
            val backJpeg: ByteArray
            try {
                frontJpeg = ImagePdfEngine.bitmapToJpegBytes(frontProc, 85)
                backJpeg = ImagePdfEngine.bitmapToJpegBytes(backProc, 85)
            } finally {
                if (frontProc !== frontRaw) frontProc.recycle()
                if (backProc !== backRaw) backProc.recycle()
                frontRaw.recycle()
                backRaw.recycle()
            }

            PDDocument(memSetting).use { doc ->
                val pageRect = PDRectangle.A4 // 595 x 842 pt
                val page = PDPage(pageRect)
                doc.addPage(page)

                val frontImg = JPEGFactory.createFromStream(doc, ByteArrayInputStream(frontJpeg))
                val backImg = JPEGFactory.createFromStream(doc, ByteArrayInputStream(backJpeg))

                val clampedScale = cardScaleFraction.coerceIn(0.45f, 0.86f)
                val gap = 36f
                val pageMargin = 32f

                PDPageContentStream(doc, page).use { cs ->
                    if (stackedVertically) {
                        val maxBoxW = (pageRect.width - pageMargin * 2f) * clampedScale
                        val maxBoxH = (pageRect.height - pageMargin * 2f - gap) / 2f

                        val fScale = min(maxBoxW / frontImg.width.coerceAtLeast(1), maxBoxH / frontImg.height.coerceAtLeast(1))
                        val fW = frontImg.width * fScale
                        val fH = frontImg.height * fScale

                        val bScale = min(maxBoxW / backImg.width.coerceAtLeast(1), maxBoxH / backImg.height.coerceAtLeast(1))
                        val bW = backImg.width * bScale
                        val bH = backImg.height * bScale

                        val totalH = fH + gap + bH
                        val startTopY = (pageRect.height + totalH) / 2f
                        val frontX = (pageRect.width - fW) / 2f
                        val frontY = startTopY - fH
                        val backX = (pageRect.width - bW) / 2f
                        val backY = frontY - gap - bH

                        drawBorderedImage(cs, frontImg, frontX, frontY, fW, fH)
                        drawBorderedImage(cs, backImg, backX, backY, bW, bH)
                    } else {
                        // Side by side horizontally centered on A4
                        val maxBoxW = ((pageRect.width - pageMargin * 2f - gap) / 2f) * (clampedScale / 0.62f).coerceAtMost(1.0f)
                        val maxBoxH = pageRect.height * 0.55f

                        val fScale = min(maxBoxW / frontImg.width.coerceAtLeast(1), maxBoxH / frontImg.height.coerceAtLeast(1))
                        val fW = frontImg.width * fScale
                        val fH = frontImg.height * fScale

                        val bScale = min(maxBoxW / backImg.width.coerceAtLeast(1), maxBoxH / backImg.height.coerceAtLeast(1))
                        val bW = backImg.width * bScale
                        val bH = backImg.height * bScale

                        val totalW = fW + gap + bW
                        val startX = (pageRect.width - totalW) / 2f
                        val frontY = (pageRect.height - fH) / 2f
                        val backY = (pageRect.height - bH) / 2f

                        drawBorderedImage(cs, frontImg, startX, frontY, fW, fH)
                        drawBorderedImage(cs, backImg, startX + fW + gap, backY, bW, bH)
                    }
                }

                FileOutputStream(tempPdf).use { fos ->
                    doc.save(fos)
                    fos.flush()
                }
            }

            ImagePdfEngine.commitTempPdf(
                context = context,
                tempPdf = tempPdf,
                outputBaseName = outputBaseName,
                pageCount = 1,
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

    private fun drawBorderedImage(
        cs: PDPageContentStream,
        image: com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ) {
        cs.drawImage(image, x, y, w, h)
        cs.setLineWidth(0.75f)
        cs.setStrokingColor(200, 208, 220)
        cs.addRect(x, y, w, h)
        cs.stroke()
    }
}

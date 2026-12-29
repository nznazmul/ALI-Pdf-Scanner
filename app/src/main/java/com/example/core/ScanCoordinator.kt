package com.example.core

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.example.data.PdfDocumentItem
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates Google ML Kit Document Scanner (primary, when its dynamic module is installed)
 * and safely persists scanned PDFs into the app's private library folder (filesDir/saved_pdfs/).
 */
object ScanCoordinator {

    fun buildScannerOptions(
        pageLimit: Int = 50,
        allowGalleryImport: Boolean = true,
        includePdf: Boolean = true,
        includeJpeg: Boolean = false
    ): GmsDocumentScannerOptions {
        val builder = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(allowGalleryImport)
            .setPageLimit(pageLimit.coerceIn(1, 100))
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)

        when {
            includePdf && includeJpeg -> builder.setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
            )
            includeJpeg -> builder.setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            else -> builder.setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
        }
        return builder.build()
    }

    /**
     * Safely checks whether Google Play Services is available and up-to-date on this device.
     */
    fun isPlayServicesReady(context: Context): Boolean {
        return try {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Obtains an IntentSender for ML Kit Document Scanner ONLY when Google Play Services
     * and the optional ML Kit Document Scanner module are already installed and ready.
     * Otherwise calls [onFailure] immediately so the UI launches the built-in CameraX scanner
     * directly without showing Google Play Services' "Something went wrong" installer screen.
     */
    fun getStartScanIntentSender(
        activity: Activity,
        options: GmsDocumentScannerOptions,
        onReady: (IntentSender) -> Unit,
        onFailure: (Throwable) -> Unit
    ) {
        val reported = AtomicBoolean(false)
        val mainHandler = Handler(Looper.getMainLooper())
        lateinit var timeoutRunnable: Runnable
        timeoutRunnable = Runnable {
            if (reported.compareAndSet(false, true)) {
                onFailure(IllegalStateException("Play Services module check timed out"))
            }
        }
        fun reportFailure(error: Throwable) {
            mainHandler.removeCallbacks(timeoutRunnable)
            if (reported.compareAndSet(false, true)) {
                onFailure(error)
            }
        }

        if (!isPlayServicesReady(activity)) {
            reportFailure(IllegalStateException("Google Play Services unavailable"))
            return
        }

        mainHandler.postDelayed(timeoutRunnable, 2500L)
        try {
            val scanner = GmsDocumentScanning.getClient(options)
            val moduleInstallClient = ModuleInstall.getClient(activity)
            moduleInstallClient.areModulesAvailable(scanner)
                .addOnSuccessListener { response ->
                    if (!response.areModulesAvailable()) {
                        reportFailure(IllegalStateException("ML Kit document scanner module not installed"))
                        return@addOnSuccessListener
                    }
                    try {
                        scanner.getStartScanIntent(activity)
                            .addOnSuccessListener { intentSender ->
                                mainHandler.removeCallbacks(timeoutRunnable)
                                if (reported.compareAndSet(false, true)) {
                                    onReady(intentSender)
                                }
                            }
                            .addOnFailureListener { error ->
                                reportFailure(error)
                            }
                    } catch (t: Throwable) {
                        reportFailure(t)
                    }
                }
                .addOnFailureListener { error ->
                    reportFailure(error)
                }
        } catch (t: Throwable) {
            reportFailure(t)
        }
    }

    fun defaultScanFileName(prefix: String = "Scan"): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${prefix}_$stamp.pdf"
    }

    /**
     * Copies an ML Kit scanned PDF URI into private app storage (`filesDir/saved_pdfs/`)
     * atomically and returns a persistable [PdfDocumentItem] flagged as `isScanned = true`.
     */
    suspend fun saveMlKitPdfResult(
        context: Context,
        result: GmsDocumentScanningResult,
        preferredBaseName: String? = null
    ): PdfDocumentItem? = withContext(Dispatchers.IO) {
        val pdfResult = result.pdf ?: return@withContext null
        val sourceUri = pdfResult.uri
        val rawBase = preferredBaseName?.takeIf { it.isNotBlank() }
            ?: defaultScanFileName("Scan")
        val sanitized = UriFileOps.sanitizeFileName(rawBase)
        val desiredName = if (sanitized.endsWith(".pdf", ignoreCase = true)) sanitized else "$sanitized.pdf"
        val destDir = UriFileOps.savedPdfsDir(context).apply { if (!exists()) mkdirs() }
        val destFile = uniqueFile(destDir, desiredName)
        val tempFile = File(
            PdfEngine.decryptedDir(context).apply { if (!exists()) mkdirs() },
            "scan_tmp_${System.nanoTime()}.pdf"
        )

        try {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return@withContext null
            input.use { stream ->
                FileOutputStream(tempFile).use { fos ->
                    stream.copyTo(fos, bufferSize = 32 * 1024)
                    fos.flush()
                }
            }
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                return@withContext null
            }

            val moved = tempFile.renameTo(destFile)
            if (!moved) {
                tempFile.inputStream().use { copyIn ->
                    FileOutputStream(destFile).use { fos ->
                        copyIn.copyTo(fos, bufferSize = 32 * 1024)
                        fos.flush()
                    }
                }
            }
            if (!destFile.exists() || destFile.length() <= 0L) {
                destFile.delete()
                return@withContext null
            }

            val pageCount = pdfResult.pageCount.takeIf { it > 0 } ?: probePageCount(context, destFile)

            PdfDocumentItem(
                uriString = Uri.fromFile(destFile).toString(),
                displayName = destFile.name,
                sizeBytes = destFile.length(),
                lastModifiedMs = destFile.lastModified(),
                pageCount = pageCount,
                lastReadPage = 0,
                lastOpenedMs = 0L,
                isFavorite = false,
                isPasswordProtected = false,
                isAppManaged = true,
                canRename = true,
                canDelete = true,
                isPersistable = true,
                isScanned = true
            )
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun probePageCount(context: Context, file: File): Int {
        return runCatching {
            val memSetting = MemoryUsageSetting.setupTempFileOnly()
                .setTempDir(PdfEngine.pdfBoxTempDir(context).apply { if (!exists()) mkdirs() })
            file.inputStream().use { stream ->
                PDDocument.load(stream, "", memSetting).use { it.numberOfPages }
            }
        }.getOrDefault(0)
    }

    fun uniqueFile(dir: File, desiredName: String): File {
        val candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val dot = desiredName.lastIndexOf('.')
        val base = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ".pdf"
        var index = 1
        while (true) {
            val next = File(dir, "$base ($index)$ext")
            if (!next.exists()) return next
            index++
        }
    }
}

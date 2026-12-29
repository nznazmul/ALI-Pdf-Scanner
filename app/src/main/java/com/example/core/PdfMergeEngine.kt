package com.example.core

import android.content.Context
import android.net.Uri
import com.example.data.PdfDocumentItem
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

data class PdfInspection(
    val pageCount: Int,
    val isEncrypted: Boolean,
    val isReadable: Boolean,
    val isCorrupt: Boolean
)

sealed interface VerifyPasswordResult {
    data class Valid(val pageCount: Int) : VerifyPasswordResult
    data object InvalidPassword : VerifyPasswordResult
    data object Corrupt : VerifyPasswordResult
    data object AccessDenied : VerifyPasswordResult
    data object OutOfMemory : VerifyPasswordResult
}

data class MergeSourceInput(
    val uriString: String,
    val displayName: String,
    val inMemoryPassword: String? = null
)

enum class MergeErrorKind {
    ENCRYPTED_MISSING_PASSWORD,
    WRONG_PASSWORD,
    CORRUPT_FILE,
    ACCESS_DENIED,
    OUT_OF_MEMORY,
    FAILED
}

sealed interface MergeResult {
    data class Success(val mergedItem: PdfDocumentItem) : MergeResult
    data class Failure(
        val kind: MergeErrorKind,
        val fileName: String? = null
    ) : MergeResult
}

/**
 * Low-memory PDF merge engine built on the bundled PdfBox-Android library.
 *
 * Security & memory guarantees:
 * - Always uses MemoryUsageSetting.setupTempFileOnly() inside private cacheDir/pdfbox_temp/.
 * - Stages decrypted temp files inside private cacheDir/decrypted_pdfs/merge_<uuid>/.
 * - Writes output to a temporary file first and moves into filesDir/saved_pdfs/ only on success.
 * - Cleans up ALL staged, decrypted, and partial files in a finally block on success, error, or cancel.
 */
object PdfMergeEngine {

    private fun createTempMemorySetting(context: Context): MemoryUsageSetting {
        val scratchDir = PdfEngine.pdfBoxTempDir(context).apply { if (!exists()) mkdirs() }
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(scratchDir)
    }

    suspend fun inspectPdf(context: Context, uri: Uri): PdfInspection = withContext(Dispatchers.IO) {
        val memSetting = createTempMemorySetting(context)
        return@withContext try {
            val stream = openInputStream(context, uri)
                ?: return@withContext PdfInspection(0, isEncrypted = false, isReadable = false, isCorrupt = false)
            stream.use { input ->
                try {
                    PDDocument.load(input, "", memSetting).use { doc ->
                        PdfInspection(
                            pageCount = doc.numberOfPages,
                            isEncrypted = doc.isEncrypted,
                            isReadable = true,
                            isCorrupt = doc.numberOfPages <= 0
                        )
                    }
                } catch (_: InvalidPasswordException) {
                    PdfInspection(0, isEncrypted = true, isReadable = true, isCorrupt = false)
                } catch (_: Exception) {
                    PdfInspection(0, isEncrypted = false, isReadable = true, isCorrupt = true)
                }
            }
        } catch (_: SecurityException) {
            PdfInspection(0, isEncrypted = false, isReadable = false, isCorrupt = false)
        } catch (_: Exception) {
            PdfInspection(0, isEncrypted = false, isReadable = true, isCorrupt = true)
        }
    }

    suspend fun verifyPassword(
        context: Context,
        uri: Uri,
        password: String
    ): VerifyPasswordResult = withContext(Dispatchers.IO) {
        val memSetting = createTempMemorySetting(context)
        val inputStream = try {
            openInputStream(context, uri)
        } catch (_: SecurityException) {
            return@withContext VerifyPasswordResult.AccessDenied
        } catch (_: Exception) {
            return@withContext VerifyPasswordResult.Corrupt
        } ?: return@withContext VerifyPasswordResult.AccessDenied

        try {
            inputStream.use { stream ->
                PDDocument.load(stream, password, memSetting).use { doc ->
                    if (doc.numberOfPages <= 0) {
                        VerifyPasswordResult.Corrupt
                    } else {
                        VerifyPasswordResult.Valid(doc.numberOfPages)
                    }
                }
            }
        } catch (_: InvalidPasswordException) {
            VerifyPasswordResult.InvalidPassword
        } catch (_: OutOfMemoryError) {
            VerifyPasswordResult.OutOfMemory
        } catch (_: SecurityException) {
            VerifyPasswordResult.AccessDenied
        } catch (_: Exception) {
            VerifyPasswordResult.Corrupt
        }
    }

    suspend fun mergePdfs(
        context: Context,
        sources: List<MergeSourceInput>,
        outputBaseName: String,
        onProgress: (currentIndex: Int, total: Int, isCombining: Boolean) -> Unit
    ): MergeResult = withContext(Dispatchers.IO) {
        if (sources.size < 2) {
            return@withContext MergeResult.Failure(MergeErrorKind.FAILED)
        }

        val sessionWorkDir = File(PdfEngine.decryptedDir(context), "merge_${UUID.randomUUID()}").apply {
            mkdirs()
        }
        val memSetting = createTempMemorySetting(context)
        val stagedFiles = ArrayList<File>(sources.size)
        val partialOutput = File(sessionWorkDir, "merged_partial.pdf")
        var totalPages = 0

        try {
            // Stage (and decrypt when needed) every input document to seekable temp files
            sources.forEachIndexed { idx, source ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, sources.size, false)

                val uri = runCatching { Uri.parse(source.uriString) }.getOrNull()
                    ?: return@withContext MergeResult.Failure(MergeErrorKind.ACCESS_DENIED, source.displayName)

                val inputStream = try {
                    openInputStream(context, uri)
                } catch (_: SecurityException) {
                    return@withContext MergeResult.Failure(MergeErrorKind.ACCESS_DENIED, source.displayName)
                } catch (_: Exception) {
                    return@withContext MergeResult.Failure(MergeErrorKind.CORRUPT_FILE, source.displayName)
                } ?: return@withContext MergeResult.Failure(MergeErrorKind.ACCESS_DENIED, source.displayName)

                val stagedFile = File(sessionWorkDir, "src_${idx}.pdf")
                val docResult: MergeErrorKind? = inputStream.use { stream ->
                    try {
                        val loaded = if (source.inMemoryPassword != null) {
                            PDDocument.load(stream, source.inMemoryPassword, memSetting)
                        } else {
                            PDDocument.load(stream, "", memSetting)
                        }
                        loaded.use { doc ->
                            if (doc.numberOfPages <= 0) {
                                return@use MergeErrorKind.CORRUPT_FILE
                            }
                            totalPages += doc.numberOfPages
                            if (doc.isEncrypted) {
                                doc.isAllSecurityToBeRemoved = true
                                FileOutputStream(stagedFile).use { fos ->
                                    doc.save(fos)
                                    fos.flush()
                                }
                            } else {
                                // Copy stream directly when unencrypted for speed and stability
                                doc.close()
                                val rawStream = openInputStream(context, uri)
                                    ?: return@use MergeErrorKind.ACCESS_DENIED
                                rawStream.use { copyIn ->
                                    FileOutputStream(stagedFile).use { fos ->
                                        copyIn.copyTo(fos, bufferSize = 32 * 1024)
                                        fos.flush()
                                    }
                                }
                            }
                            null
                        }
                    } catch (_: InvalidPasswordException) {
                        if (source.inMemoryPassword == null) {
                            MergeErrorKind.ENCRYPTED_MISSING_PASSWORD
                        } else {
                            MergeErrorKind.WRONG_PASSWORD
                        }
                    } catch (_: OutOfMemoryError) {
                        MergeErrorKind.OUT_OF_MEMORY
                    } catch (_: SecurityException) {
                        MergeErrorKind.ACCESS_DENIED
                    } catch (_: Exception) {
                        MergeErrorKind.CORRUPT_FILE
                    }
                }

                if (docResult != null) {
                    return@withContext MergeResult.Failure(docResult, source.displayName)
                }
                if (!stagedFile.exists() || stagedFile.length() <= 0L) {
                    return@withContext MergeResult.Failure(MergeErrorKind.CORRUPT_FILE, source.displayName)
                }
                stagedFiles.add(stagedFile)
            }

            coroutineContext.ensureActive()
            onProgress(sources.size, sources.size, true)

            // Merge staged files using temp-file-only memory setting
            val merger = PDFMergerUtility()
            merger.destinationFileName = partialOutput.absolutePath
            stagedFiles.forEach { file ->
                merger.addSource(file)
            }
            merger.mergeDocuments(memSetting)

            coroutineContext.ensureActive()

            if (!partialOutput.exists() || partialOutput.length() <= 0L) {
                return@withContext MergeResult.Failure(MergeErrorKind.FAILED)
            }

            // Atomically move final PDF into filesDir/saved_pdfs/
            val sanitized = UriFileOps.sanitizeFileName(outputBaseName)
            val desiredName = if (sanitized.endsWith(".pdf", ignoreCase = true)) sanitized else "$sanitized.pdf"
            val destFile = uniqueSavedFile(UriFileOps.savedPdfsDir(context), desiredName)

            val moved = partialOutput.renameTo(destFile)
            if (!moved) {
                partialOutput.inputStream().use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                        output.flush()
                    }
                }
            }

            if (!destFile.exists() || destFile.length() <= 0L) {
                destFile.delete()
                return@withContext MergeResult.Failure(MergeErrorKind.FAILED)
            }

            MergeResult.Success(
                PdfDocumentItem(
                    uriString = Uri.fromFile(destFile).toString(),
                    displayName = destFile.name,
                    sizeBytes = destFile.length(),
                    lastModifiedMs = destFile.lastModified(),
                    pageCount = totalPages,
                    lastReadPage = 0,
                    lastOpenedMs = 0L,
                    isFavorite = false,
                    isPasswordProtected = false,
                    isAppManaged = true,
                    canRename = true,
                    canDelete = true,
                    isPersistable = true
                )
            )
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: OutOfMemoryError) {
            MergeResult.Failure(MergeErrorKind.OUT_OF_MEMORY)
        } catch (_: SecurityException) {
            MergeResult.Failure(MergeErrorKind.ACCESS_DENIED)
        } catch (_: Exception) {
            MergeResult.Failure(MergeErrorKind.FAILED)
        } finally {
            // Unconditionally wipe all staged, decrypted, and partial files
            runCatching { sessionWorkDir.deleteRecursively() }
        }
    }

    private fun openInputStream(context: Context, uri: Uri): java.io.InputStream? {
        return when (uri.scheme) {
            "file" -> File(uri.path ?: return null).inputStream()
            else -> context.contentResolver.openInputStream(uri)
        }
    }

    private fun uniqueSavedFile(dir: File, desiredName: String): File {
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

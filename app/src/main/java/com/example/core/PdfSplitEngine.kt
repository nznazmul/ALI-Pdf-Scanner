package com.example.core

import android.content.Context
import android.net.Uri
import com.example.data.PdfDocumentItem
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

enum class SplitMode {
    /** Extract all selected pages combined into a single new PDF. */
    EXTRACT_TO_ONE,

    /** Save each comma-separated page or range as its own PDF file. */
    SPLIT_BY_RANGE,

    /** Save each selected page (or every page if empty) as an individual 1-page PDF. */
    EACH_PAGE
}

data class PageRangeGroup(
    val startOneBased: Int,
    val endOneBased: Int,
    val label: String
) {
    val pages: IntRange get() = startOneBased..endOneBased
    val count: Int get() = endOneBased - startOneBased + 1
}

sealed interface RangeParseResult {
    data class Valid(
        val groups: List<PageRangeGroup>,
        val uniquePageCount: Int
    ) : RangeParseResult

    data object Empty : RangeParseResult
    data object InvalidSyntax : RangeParseResult
    data class OutOfBounds(val maxPage: Int) : RangeParseResult
    data object ReversedRange : RangeParseResult
}

enum class SplitErrorKind {
    ENCRYPTED_MISSING_PASSWORD,
    WRONG_PASSWORD,
    CORRUPT_FILE,
    ACCESS_DENIED,
    OUT_OF_MEMORY,
    NO_PAGES_SELECTED,
    FAILED
}

sealed interface SplitResult {
    data class Success(val outputItems: List<PdfDocumentItem>) : SplitResult
    data class Failure(val kind: SplitErrorKind) : SplitResult
}

/**
 * Low-memory PDF Split engine built on the bundled PdfBox-Android library.
 *
 * Security & memory guarantees:
 * - Always loads with MemoryUsageSetting.setupTempFileOnly() inside cacheDir/pdfbox_temp/.
 * - Writes temporary output files under cacheDir/decrypted_pdfs/split_<uuid>/ and moves them
 *   into filesDir/saved_pdfs/ only after successful completion.
 * - Unconditionally purges all temp/decrypted/partial files in finally (including on cancel).
 */
object PdfSplitEngine {

    /**
     * Parses expressions such as "1-3, 5, 8-10" against a document's total [pageCount].
     */
    fun parsePageRanges(raw: String, pageCount: Int): RangeParseResult {
        if (pageCount <= 0) return RangeParseResult.OutOfBounds(0)
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return RangeParseResult.Empty

        val tokens = trimmed.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return RangeParseResult.Empty

        val groups = ArrayList<PageRangeGroup>(tokens.size)
        val uniquePages = LinkedHashSet<Int>()

        for (token in tokens) {
            val normalized = token.replace('–', '-').replace('—', '-')
            if ('-' in normalized) {
                val parts = normalized.split('-')
                if (parts.size != 2) return RangeParseResult.InvalidSyntax
                val start = parts[0].trim().toIntOrNull() ?: return RangeParseResult.InvalidSyntax
                val end = parts[1].trim().toIntOrNull() ?: return RangeParseResult.InvalidSyntax
                if (start < 1 || end < 1 || start > pageCount || end > pageCount) {
                    return RangeParseResult.OutOfBounds(pageCount)
                }
                if (start > end) {
                    return RangeParseResult.ReversedRange
                }
                val label = if (start == end) "$start" else "$start-$end"
                groups.add(PageRangeGroup(start, end, label))
                for (p in start..end) uniquePages.add(p)
            } else {
                val page = normalized.toIntOrNull() ?: return RangeParseResult.InvalidSyntax
                if (page < 1 || page > pageCount) {
                    return RangeParseResult.OutOfBounds(pageCount)
                }
                groups.add(PageRangeGroup(page, page, "$page"))
                uniquePages.add(page)
            }
        }

        return RangeParseResult.Valid(groups = groups, uniquePageCount = uniquePages.size)
    }

    /**
     * Returns the exact list of output page groups that will be written for [mode].
     */
    fun computeOutputSpecs(
        mode: SplitMode,
        parsedGroups: List<PageRangeGroup>,
        totalPageCount: Int
    ): List<Pair<String, List<Int>>> {
        return when (mode) {
            SplitMode.EXTRACT_TO_ONE -> {
                val orderedUnique = LinkedHashSet<Int>()
                parsedGroups.forEach { group ->
                    for (p in group.pages) orderedUnique.add(p)
                }
                if (orderedUnique.isEmpty()) emptyList()
                else {
                    val label = if (parsedGroups.size == 1) {
                        "p${parsedGroups.first().label}"
                    } else {
                        "extracted_${orderedUnique.size}p"
                    }
                    listOf(label to orderedUnique.toList())
                }
            }
            SplitMode.SPLIT_BY_RANGE -> {
                parsedGroups.map { group ->
                    val label = if (group.startOneBased == group.endOneBased) {
                        "page_${group.startOneBased}"
                    } else {
                        "p${group.startOneBased}-${group.endOneBased}"
                    }
                    label to group.pages.toList()
                }
            }
            SplitMode.EACH_PAGE -> {
                val pages = if (parsedGroups.isEmpty()) {
                    (1..totalPageCount).toList()
                } else {
                    val orderedUnique = LinkedHashSet<Int>()
                    parsedGroups.forEach { group ->
                        for (p in group.pages) orderedUnique.add(p)
                    }
                    orderedUnique.toList()
                }
                pages.map { page -> "page_$page" to listOf(page) }
            }
        }
    }

    suspend fun splitPdf(
        context: Context,
        uriString: String,
        inMemoryPassword: String?,
        mode: SplitMode,
        groups: List<PageRangeGroup>,
        outputPrefix: String,
        onProgress: (currentIndex: Int, total: Int) -> Unit
    ): SplitResult = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return@withContext SplitResult.Failure(SplitErrorKind.ACCESS_DENIED)

        val scratchDir = PdfEngine.pdfBoxTempDir(context).apply { if (!exists()) mkdirs() }
        val memSetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(scratchDir)
        val sessionWorkDir = File(PdfEngine.decryptedDir(context), "split_${UUID.randomUUID()}").apply {
            mkdirs()
        }

        val createdFiles = ArrayList<File>()
        try {
            val inputStream = try {
                if (uri.scheme == "file") {
                    File(uri.path ?: return@withContext SplitResult.Failure(SplitErrorKind.ACCESS_DENIED)).inputStream()
                } else {
                    context.contentResolver.openInputStream(uri)
                        ?: return@withContext SplitResult.Failure(SplitErrorKind.ACCESS_DENIED)
                }
            } catch (_: SecurityException) {
                return@withContext SplitResult.Failure(SplitErrorKind.ACCESS_DENIED)
            } catch (_: Exception) {
                return@withContext SplitResult.Failure(SplitErrorKind.CORRUPT_FILE)
            }

            inputStream.use { stream ->
                val sourceDoc = try {
                    if (inMemoryPassword != null) {
                        PDDocument.load(stream, inMemoryPassword, memSetting)
                    } else {
                        PDDocument.load(stream, "", memSetting)
                    }
                } catch (_: InvalidPasswordException) {
                    return@withContext SplitResult.Failure(
                        if (inMemoryPassword == null) SplitErrorKind.ENCRYPTED_MISSING_PASSWORD
                        else SplitErrorKind.WRONG_PASSWORD
                    )
                } catch (_: OutOfMemoryError) {
                    return@withContext SplitResult.Failure(SplitErrorKind.OUT_OF_MEMORY)
                } catch (_: Exception) {
                    return@withContext SplitResult.Failure(SplitErrorKind.CORRUPT_FILE)
                }

                sourceDoc.use { doc ->
                    if (doc.numberOfPages <= 0) {
                        return@withContext SplitResult.Failure(SplitErrorKind.CORRUPT_FILE)
                    }
                    val specs = computeOutputSpecs(mode, groups, doc.numberOfPages)
                    if (specs.isEmpty()) {
                        return@withContext SplitResult.Failure(SplitErrorKind.NO_PAGES_SELECTED)
                    }

                    val cleanPrefix = UriFileOps.sanitizeFileName(outputPrefix)
                        .removeSuffix(".pdf")
                        .removeSuffix(".PDF")
                        .ifBlank { "Split" }

                    val savedDir = UriFileOps.savedPdfsDir(context)
                    val stagedOutputs = ArrayList<Triple<File, String, Int>>(specs.size)

                    specs.forEachIndexed { idx, (suffix, oneBasedPages) ->
                        coroutineContext.ensureActive()
                        onProgress(idx + 1, specs.size)

                        val tempOut = File(sessionWorkDir, "out_$idx.pdf")
                        PDDocument(memSetting).use { outDoc ->
                            for (pageNum in oneBasedPages) {
                                coroutineContext.ensureActive()
                                val pageIdx = pageNum - 1
                                if (pageIdx in 0 until doc.numberOfPages) {
                                    outDoc.importPage(doc.getPage(pageIdx))
                                }
                            }
                            outDoc.isAllSecurityToBeRemoved = true
                            FileOutputStream(tempOut).use { fos ->
                                outDoc.save(fos)
                                fos.flush()
                            }
                        }

                        if (!tempOut.exists() || tempOut.length() <= 0L) {
                            return@withContext SplitResult.Failure(SplitErrorKind.FAILED)
                        }
                        stagedOutputs.add(Triple(tempOut, "${cleanPrefix}_${suffix}.pdf", oneBasedPages.size))
                    }

                    // Atomically promote all completed outputs into filesDir/saved_pdfs/
                    val items = ArrayList<PdfDocumentItem>(stagedOutputs.size)
                    for ((tempOut, desiredName, pageCount) in stagedOutputs) {
                        coroutineContext.ensureActive()
                        val destFile = uniqueSavedFile(savedDir, desiredName)
                        val moved = tempOut.renameTo(destFile)
                        if (!moved) {
                            tempOut.inputStream().use { input ->
                                FileOutputStream(destFile).use { output ->
                                    input.copyTo(output, bufferSize = 32 * 1024)
                                    output.flush()
                                }
                            }
                        }
                        if (!destFile.exists() || destFile.length() <= 0L) {
                            destFile.delete()
                            return@withContext SplitResult.Failure(SplitErrorKind.FAILED)
                        }
                        createdFiles.add(destFile)
                        items.add(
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
                                isPersistable = true
                            )
                        )
                    }

                    SplitResult.Success(items)
                }
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            // Remove any partially promoted files if canceled mid-promotion
            createdFiles.forEach { runCatching { it.delete() } }
            throw cancel
        } catch (_: OutOfMemoryError) {
            createdFiles.forEach { runCatching { it.delete() } }
            SplitResult.Failure(SplitErrorKind.OUT_OF_MEMORY)
        } catch (_: SecurityException) {
            createdFiles.forEach { runCatching { it.delete() } }
            SplitResult.Failure(SplitErrorKind.ACCESS_DENIED)
        } catch (_: Exception) {
            createdFiles.forEach { runCatching { it.delete() } }
            SplitResult.Failure(SplitErrorKind.FAILED)
        } finally {
            runCatching { sessionWorkDir.deleteRecursively() }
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

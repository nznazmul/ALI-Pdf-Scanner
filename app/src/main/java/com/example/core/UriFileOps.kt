package com.example.core

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

sealed class FileOpResult {
    data class Success(
        val newUriString: String,
        val newDisplayName: String,
        val newLastModifiedMs: Long,
        val newSizeBytes: Long
    ) : FileOpResult()

    data object Unsupported : FileOpResult()
    data class Failure(val reason: String? = null) : FileOpResult()
}

object UriFileOps {

    private const val SAVED_PDFS_DIR = "saved_pdfs"
    private const val SHARED_CACHE_DIR = "shared_pdfs"

    fun savedPdfsDir(context: Context): File = File(context.filesDir, SAVED_PDFS_DIR).apply {
        if (!exists()) mkdirs()
    }

    fun isAppManagedUri(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        val savedPath = runCatching { savedPdfsDir(context).canonicalPath }.getOrNull() ?: return false
        val filePath = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
        return filePath.startsWith(savedPath)
    }

    fun queryCapabilities(context: Context, uri: Uri): Pair<Boolean, Boolean> {
        return when (uri.scheme) {
            "file" -> {
                val file = uri.path?.let { File(it) }
                val writable = file != null && file.exists() && file.parentFile?.canWrite() == true
                writable to writable
            }
            "content" -> {
                if (!DocumentsContract.isDocumentUri(context, uri)) {
                    false to false
                } else {
                    runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val flags = cursor.getInt(0)
                                val canRename = (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0
                                val canDelete = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                                canRename to canDelete
                            } else {
                                false to false
                            }
                        } ?: (false to false)
                    }.getOrDefault(false to false)
                }
            }
            else -> false to false
        }
    }

    fun queryDisplayMeta(context: Context, uri: Uri): Triple<String, Long, Long> {
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) }
            if (file != null) {
                return Triple(file.name, file.length(), file.lastModified())
            }
        }
        var name = "Document.pdf"
        var size = 0L
        var lastModified = System.currentTimeMillis()
        runCatching {
            val projection = arrayOf(
                OpenableColumns.DISPLAY_NAME,
                OpenableColumns.SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor: Cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx).ifBlank { name }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                    if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                        val value = cursor.getLong(modIdx)
                        if (value > 0L) lastModified = value
                    }
                }
            }
        }
        if (!name.endsWith(".pdf", ignoreCase = true)) {
            name = "$name.pdf"
        }
        return Triple(name, size, lastModified)
    }

    fun tryTakePersistableReadPermission(context: Context, uri: Uri): Boolean {
        if (uri.scheme == "file") return true
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: SecurityException) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            true
        }.getOrElse {
            StoragePermissions.hasPersistedReadPermission(context, uri)
        }
    }

    suspend fun copyToLibrary(
        context: Context,
        sourceUri: Uri,
        desiredName: String? = null
    ): PdfDocumentItem? = withContext(Dispatchers.IO) {
        runCatching {
            val (queriedName, _, _) = queryDisplayMeta(context, sourceUri)
            val rawName = sanitizeFileName(desiredName?.takeIf { it.isNotBlank() } ?: queriedName)
            val fileName = if (rawName.endsWith(".pdf", ignoreCase = true)) rawName else "$rawName.pdf"
            val destFile = uniqueFile(savedPdfsDir(context), fileName)

            val input = if (sourceUri.scheme == "file") {
                File(sourceUri.path ?: return@runCatching null).inputStream()
            } else {
                context.contentResolver.openInputStream(sourceUri) ?: return@runCatching null
            }

            input.use { inStream ->
                FileOutputStream(destFile).use { outStream ->
                    inStream.copyTo(outStream, bufferSize = 32 * 1024)
                    outStream.flush()
                }
            }

            if (destFile.length() <= 0L) {
                destFile.delete()
                return@runCatching null
            }

            PdfDocumentItem(
                uriString = Uri.fromFile(destFile).toString(),
                displayName = destFile.name,
                sizeBytes = destFile.length(),
                lastModifiedMs = destFile.lastModified(),
                isAppManaged = true,
                canRename = true,
                canDelete = true,
                isPersistable = true
            )
        }.getOrNull()
    }

    suspend fun renameDocument(
        context: Context,
        item: PdfDocumentItem,
        requestedName: String
    ): FileOpResult = withContext(Dispatchers.IO) {
        val cleaned = sanitizeFileName(requestedName)
        if (cleaned.isBlank()) return@withContext FileOpResult.Failure("empty")
        val finalName = if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
        val uri = Uri.parse(item.uriString)

        when (uri.scheme) {
            "file" -> {
                val path = uri.path ?: return@withContext FileOpResult.Failure()
                val oldFile = File(path)
                val parent = oldFile.parentFile ?: return@withContext FileOpResult.Failure()
                val newFile = File(parent, finalName)
                if (newFile.exists() && newFile.canonicalPath != oldFile.canonicalPath) {
                    return@withContext FileOpResult.Failure("exists")
                }
                val renamed = oldFile.renameTo(newFile)
                if (renamed) {
                    FileOpResult.Success(
                        newUriString = Uri.fromFile(newFile).toString(),
                        newDisplayName = newFile.name,
                        newLastModifiedMs = newFile.lastModified(),
                        newSizeBytes = newFile.length()
                    )
                } else {
                    FileOpResult.Failure()
                }
            }
            "content" -> {
                val (canRename, _) = queryCapabilities(context, uri)
                if (!canRename || !DocumentsContract.isDocumentUri(context, uri)) {
                    return@withContext FileOpResult.Unsupported
                }
                runCatching {
                    val newUri = DocumentsContract.renameDocument(context.contentResolver, uri, finalName)
                        ?: return@withContext FileOpResult.Failure()
                    val (metaName, metaSize, metaMod) = queryDisplayMeta(context, newUri)
                    FileOpResult.Success(
                        newUriString = newUri.toString(),
                        newDisplayName = metaName,
                        newLastModifiedMs = metaMod,
                        newSizeBytes = metaSize
                    )
                }.getOrElse {
                    FileOpResult.Failure(it.message)
                }
            }
            else -> FileOpResult.Unsupported
        }
    }

    suspend fun deleteDocument(
        context: Context,
        item: PdfDocumentItem
    ): FileOpResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(item.uriString)
        when (uri.scheme) {
            "file" -> {
                val path = uri.path ?: return@withContext FileOpResult.Failure()
                val file = File(path)
                if (!file.exists()) {
                    return@withContext FileOpResult.Success(item.uriString, item.displayName, 0L, 0L)
                }
                if (file.delete()) {
                    FileOpResult.Success(item.uriString, item.displayName, 0L, 0L)
                } else {
                    FileOpResult.Failure()
                }
            }
            "content" -> {
                val (_, canDelete) = queryCapabilities(context, uri)
                if (!canDelete || !DocumentsContract.isDocumentUri(context, uri)) {
                    return@withContext FileOpResult.Unsupported
                }
                runCatching {
                    val deleted = DocumentsContract.deleteDocument(context.contentResolver, uri)
                    if (deleted) {
                        FileOpResult.Success(item.uriString, item.displayName, 0L, 0L)
                    } else {
                        FileOpResult.Failure()
                    }
                }.getOrElse {
                    FileOpResult.Failure(it.message)
                }
            }
            else -> FileOpResult.Unsupported
        }
    }

    suspend fun buildShareIntent(context: Context, item: PdfDocumentItem): Intent? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(item.uriString)
            val shareUri: Uri = when (uri.scheme) {
                "file" -> {
                    val file = File(uri.path ?: return@runCatching null)
                    if (!file.exists()) return@runCatching null
                    try {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                    } catch (_: IllegalArgumentException) {
                        // Copy to cache shared dir if outside configured FileProvider roots
                        val sharedDir = File(context.cacheDir, SHARED_CACHE_DIR).apply { mkdirs() }
                        val temp = File(sharedDir, sanitizeFileName(item.displayName))
                        file.inputStream().use { input ->
                            FileOutputStream(temp).use { out -> input.copyTo(out) }
                        }
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            temp
                        )
                    }
                }
                else -> uri
            }
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    suspend fun buildMultiShareIntent(context: Context, items: List<PdfDocumentItem>): Intent? =
        withContext(Dispatchers.IO) {
            if (items.isEmpty()) return@withContext null
            if (items.size == 1) return@withContext buildShareIntent(context, items.first())
            runCatching {
                val uris = ArrayList<Uri>(items.size)
                for (item in items) {
                    val uri = Uri.parse(item.uriString)
                    val shareUri = when (uri.scheme) {
                        "file" -> {
                            val file = File(uri.path ?: continue)
                            if (!file.exists()) continue
                            try {
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                            } catch (_: IllegalArgumentException) {
                                val sharedDir = File(context.cacheDir, SHARED_CACHE_DIR).apply { mkdirs() }
                                val temp = File(sharedDir, sanitizeFileName(item.displayName))
                                file.inputStream().use { input ->
                                    FileOutputStream(temp).use { out -> input.copyTo(out) }
                                }
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    temp
                                )
                            }
                        }
                        else -> uri
                    }
                    uris.add(shareUri)
                }
                if (uris.isEmpty()) return@runCatching null
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "application/pdf"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.getOrNull()
        }

    fun hasInvalidFileNameChars(name: String): Boolean {
        return name.any { it in listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|') }
    }

    fun sanitizeFileName(name: String): String {
        return name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "Document.pdf" }
    }

    private fun uniqueFile(dir: File, desiredName: String): File {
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

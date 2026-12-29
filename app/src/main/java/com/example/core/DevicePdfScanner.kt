package com.example.core

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class DevicePdfScanner(private val context: Context) {

    suspend fun scanAllPdfs(): List<PdfDocumentItem> = withContext(Dispatchers.IO) {
        val byPathOrUri = LinkedHashMap<String, PdfDocumentItem>()

        // 1. Always include PDFs saved inside ALI PDF's private library folder (filesDir/saved_pdfs)
        val savedDir = UriFileOps.savedPdfsDir(context)
        if (savedDir.exists()) {
            savedDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".pdf", ignoreCase = true) && it.length() > 0L }
                ?.forEach { file ->
                    val uri = Uri.fromFile(file)
                    val item = PdfDocumentItem(
                        uriString = uri.toString(),
                        displayName = file.name,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified(),
                        isAppManaged = true,
                        canRename = true,
                        canDelete = true,
                        isPersistable = true
                    )
                    byPathOrUri[file.canonicalPath] = item
                }
        }

        // 2. Scan shared device storage only when permission is granted
        if (StoragePermissions.hasFullStorageAccess(context)) {
            scanViaMediaStore(byPathOrUri)
            scanPublicDirectories(byPathOrUri)
        }

        byPathOrUri.values.toList()
    }

    private fun scanViaMediaStore(target: MutableMap<String, PdfDocumentItem>) {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE
        )
        val selection = "${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR LOWER(${MediaStore.Files.FileColumns.DISPLAY_NAME}) LIKE ?"
        val selectionArgs = arrayOf("application/pdf", "%.pdf")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank()) continue
                    val file = File(path)
                    if (!file.exists() || !file.isFile || !file.canRead() || file.length() <= 0L) continue
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (target.containsKey(canonical)) continue

                    val displayName = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?.takeIf { it.isNotBlank() } ?: file.name
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0L } ?: file.length() else file.length()
                    val modified = if (dateCol >= 0) {
                        val sec = cursor.getLong(dateCol)
                        if (sec > 0L) sec * 1000L else file.lastModified()
                    } else file.lastModified()

                    target[canonical] = PdfDocumentItem(
                        uriString = Uri.fromFile(file).toString(),
                        displayName = displayName,
                        sizeBytes = size,
                        lastModifiedMs = modified,
                        isAppManaged = false,
                        canRename = file.canWrite(),
                        canDelete = file.canWrite(),
                        isPersistable = true
                    )
                }
            }
        }
    }

    private fun scanPublicDirectories(target: MutableMap<String, PdfDocumentItem>) {
        @Suppress("DEPRECATION")
        val root = Environment.getExternalStorageDirectory() ?: return
        if (!root.exists() || !root.canRead()) return

        val skipDirs = setOf("Android", ".thumbnails", ".cache", "decrypted_pdfs")
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.addLast(root to 0)
        val maxDepth = 6

        while (stack.isNotEmpty()) {
            val (dir, depth) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    if (depth < maxDepth && !child.name.startsWith(".") && child.name !in skipDirs) {
                        stack.addLast(child to (depth + 1))
                    }
                } else if (child.isFile && child.name.endsWith(".pdf", ignoreCase = true) && child.length() > 0L && child.canRead()) {
                    val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (!target.containsKey(canonical)) {
                        target[canonical] = PdfDocumentItem(
                            uriString = Uri.fromFile(child).toString(),
                            displayName = child.name,
                            sizeBytes = child.length(),
                            lastModifiedMs = child.lastModified(),
                            isAppManaged = false,
                            canRename = child.canWrite(),
                            canDelete = child.canWrite(),
                            isPersistable = true
                        )
                    }
                }
            }
        }
    }
}

package com.example.data

import android.content.Context
import android.net.Uri
import com.example.core.StoragePermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao
) {
    val allTracked: Flow<List<DocumentEntity>> = dao.observeAll()
    val recents: Flow<List<DocumentEntity>> = dao.observeRecents()
    val favorites: Flow<List<DocumentEntity>> = dao.observeFavorites()

    suspend fun getByUri(uriString: String): DocumentEntity? = dao.getByUri(uriString)

    suspend fun recordOpen(
        item: PdfDocumentItem,
        page: Int,
        pageCount: Int,
        isEncrypted: Boolean
    ) {
        if (!item.isPersistable) return
        val existing = dao.getByUri(item.uriString)
        val entity = (existing ?: DocumentEntity(
            uriString = item.uriString,
            displayName = item.displayName,
            sizeBytes = item.sizeBytes,
            lastModifiedMs = item.lastModifiedMs,
            isAppManaged = item.isAppManaged,
            isScanned = item.isScanned
        )).copy(
            displayName = item.displayName,
            sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else existing?.sizeBytes ?: 0L,
            lastModifiedMs = if (item.lastModifiedMs > 0L) item.lastModifiedMs else existing?.lastModifiedMs ?: System.currentTimeMillis(),
            pageCount = pageCount,
            lastReadPage = page,
            lastOpenedMs = System.currentTimeMillis(),
            isPasswordProtected = isEncrypted,
            isAppManaged = item.isAppManaged,
            isScanned = existing?.isScanned == true || item.isScanned
        )
        dao.upsert(entity)
    }

    suspend fun registerScannedDocument(item: PdfDocumentItem) {
        if (!item.isPersistable) return
        val existing = dao.getByUri(item.uriString)
        val entity = (existing ?: DocumentEntity(
            uriString = item.uriString,
            displayName = item.displayName,
            sizeBytes = item.sizeBytes,
            lastModifiedMs = item.lastModifiedMs,
            pageCount = item.pageCount,
            isAppManaged = true,
            isScanned = true
        )).copy(
            displayName = item.displayName,
            sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else existing?.sizeBytes ?: 0L,
            lastModifiedMs = if (item.lastModifiedMs > 0L) item.lastModifiedMs else existing?.lastModifiedMs ?: System.currentTimeMillis(),
            pageCount = if (item.pageCount > 0) item.pageCount else existing?.pageCount ?: 0,
            isAppManaged = true,
            isScanned = true
        )
        dao.upsert(entity)
    }

    suspend fun updateProgress(
        uriString: String,
        isPersistable: Boolean,
        page: Int,
        pageCount: Int,
        isEncrypted: Boolean
    ) {
        if (!isPersistable) return
        val existing = dao.getByUri(uriString)
        if (existing != null) {
            dao.updateReadingState(
                uriString = uriString,
                page = page,
                pageCount = pageCount,
                openedMs = System.currentTimeMillis(),
                isEncrypted = isEncrypted
            )
        }
    }

    suspend fun toggleFavorite(item: PdfDocumentItem): Boolean {
        if (!item.isPersistable) return false
        val existing = dao.getByUri(item.uriString)
        val newFav = !(existing?.isFavorite ?: item.isFavorite)
        if (existing == null) {
            dao.upsert(
                DocumentEntity(
                    uriString = item.uriString,
                    displayName = item.displayName,
                    sizeBytes = item.sizeBytes,
                    lastModifiedMs = item.lastModifiedMs,
                    pageCount = item.pageCount,
                    lastReadPage = item.lastReadPage,
                    lastOpenedMs = item.lastOpenedMs,
                    isFavorite = newFav,
                    isPasswordProtected = item.isPasswordProtected,
                    isAppManaged = item.isAppManaged,
                    isScanned = item.isScanned
                )
            )
        } else {
            dao.setFavorite(item.uriString, newFav)
        }
        return newFav
    }

    suspend fun markEncrypted(uriString: String, isEncrypted: Boolean) {
        val existing = dao.getByUri(uriString) ?: return
        if (existing.isPasswordProtected != isEncrypted) {
            dao.upsert(existing.copy(isPasswordProtected = isEncrypted))
        }
    }

    suspend fun removeByUri(uriString: String) {
        dao.deleteByUri(uriString)
    }

    suspend fun migrateUri(
        oldUri: String,
        newUri: String,
        newDisplayName: String,
        newLastModifiedMs: Long,
        newSizeBytes: Long,
        newIsAppManaged: Boolean
    ) {
        dao.migrateUri(oldUri, newUri, newDisplayName, newLastModifiedMs, newSizeBytes, newIsAppManaged)
    }

    /**
     * Removes any dead or unreadable entries from Room so Recent and Favorites
     * never show expired/deleted documents.
     */
    suspend fun pruneUnreadableEntries() = withContext(Dispatchers.IO) {
        val entries = dao.getAllSnapshot()
        for (entry in entries) {
            val uri = runCatching { Uri.parse(entry.uriString) }.getOrNull()
            if (uri == null || !StoragePermissions.isUriReadable(context, uri)) {
                dao.deleteByUri(entry.uriString)
            }
        }
    }
}

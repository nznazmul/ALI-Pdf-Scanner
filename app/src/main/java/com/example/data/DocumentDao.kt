package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE lastOpenedMs > 0 ORDER BY lastOpenedMs DESC")
    fun observeRecents(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isFavorite = 1 ORDER BY displayName COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getByUri(uriString: String): DocumentEntity?

    @Query("SELECT * FROM documents")
    suspend fun getAllSnapshot(): List<DocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DocumentEntity)

    @Query("UPDATE documents SET isFavorite = :isFavorite WHERE uriString = :uriString")
    suspend fun setFavorite(uriString: String, isFavorite: Boolean)

    @Query("UPDATE documents SET lastReadPage = :page, pageCount = :pageCount, lastOpenedMs = :openedMs, isPasswordProtected = :isEncrypted WHERE uriString = :uriString")
    suspend fun updateReadingState(
        uriString: String,
        page: Int,
        pageCount: Int,
        openedMs: Long,
        isEncrypted: Boolean
    )

    @Query("DELETE FROM documents WHERE uriString = :uriString")
    suspend fun deleteByUri(uriString: String)

    @Transaction
    suspend fun migrateUri(
        oldUri: String,
        newUri: String,
        newDisplayName: String,
        newLastModifiedMs: Long,
        newSizeBytes: Long,
        newIsAppManaged: Boolean
    ) {
        val existing = getByUri(oldUri) ?: return
        deleteByUri(oldUri)
        upsert(
            existing.copy(
                uriString = newUri,
                displayName = newDisplayName,
                lastModifiedMs = newLastModifiedMs,
                sizeBytes = if (newSizeBytes > 0L) newSizeBytes else existing.sizeBytes,
                isAppManaged = newIsAppManaged
            )
        )
    }
}

package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val pageCount: Int = 0,
    val lastReadPage: Int = 0,
    val lastOpenedMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isPasswordProtected: Boolean = false,
    val isAppManaged: Boolean = false,
    val isScanned: Boolean = false
)

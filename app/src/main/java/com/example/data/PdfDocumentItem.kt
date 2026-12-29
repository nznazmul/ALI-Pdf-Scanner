package com.example.data

data class PdfDocumentItem(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val pageCount: Int = 0,
    val lastReadPage: Int = 0,
    val lastOpenedMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isPasswordProtected: Boolean = false,
    val isAppManaged: Boolean = false,
    val canRename: Boolean = true,
    val canDelete: Boolean = true,
    val isPersistable: Boolean = true,
    val isScanned: Boolean = false
)

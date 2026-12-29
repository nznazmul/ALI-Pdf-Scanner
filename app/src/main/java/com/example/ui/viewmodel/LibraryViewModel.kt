package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.FileOpResult
import com.example.core.StoragePermissions
import com.example.core.UriFileOps
import com.example.data.DocumentEntity
import com.example.data.PdfDocumentItem
import com.example.data.SortField
import com.example.data.UserPrefs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryTab { ALL, RECENT, SCANNED, FAVORITES }

enum class LibraryMessage {
    RENAME_SUCCESS,
    RENAME_FAILED,
    RENAME_UNSUPPORTED,
    DELETE_SUCCESS,
    DELETE_FAILED,
    DELETE_UNSUPPORTED,
    FAVORITE_ADDED,
    FAVORITE_REMOVED,
    SHARE_FAILED
}

data class LibraryUiState(
    val activeTab: LibraryTab = LibraryTab.ALL,
    val searchQuery: String = "",
    val sortField: SortField = SortField.DATE,
    val sortAscending: Boolean = false,
    val hasFullStorageAccess: Boolean = false,
    val isScanning: Boolean = false,
    val items: List<PdfDocumentItem> = emptyList(),
    val allLibraryItems: List<PdfDocumentItem> = emptyList(),
    val allCount: Int = 0,
    val recentCount: Int = 0,
    val scannedCount: Int = 0,
    val favoriteCount: Int = 0,
    val prefs: UserPrefs = UserPrefs(),
    val prefsLoaded: Boolean = false
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as AliPdfApp).container
    private val repository = container.repository
    private val scanner = container.pdfScanner
    private val preferences = container.preferences
    val thumbnailCache = container.thumbnailCache

    private val _activeTab = MutableStateFlow(LibraryTab.ALL)
    private val _searchQuery = MutableStateFlow("")
    private val _hasFullStorageAccess = MutableStateFlow(
        StoragePermissions.hasFullStorageAccess(application)
    )
    private val _isScanning = MutableStateFlow(false)
    private val _scannedFiles = MutableStateFlow<List<PdfDocumentItem>>(emptyList())

    private val _messages = MutableSharedFlow<LibraryMessage>()
    val messages: SharedFlow<LibraryMessage> = _messages.asSharedFlow()

    private data class CoreInputs(
        val scanned: List<PdfDocumentItem>,
        val tracked: List<DocumentEntity>,
        val tab: LibraryTab,
        val query: String,
        val prefs: UserPrefs
    )

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(_scannedFiles, repository.allTracked, _activeTab, _searchQuery, preferences.prefsFlow) { scanned, tracked, tab, query, prefs ->
            CoreInputs(scanned, tracked, tab, query, prefs)
        },
        _hasFullStorageAccess,
        _isScanning
    ) { core, hasAccess, scanning ->
        val trackedByUri = core.tracked.associateBy { it.uriString }

        // Merge scanned device/app files with Room metadata
        val mergedAll = LinkedHashMap<String, PdfDocumentItem>()
        for (file in core.scanned) {
            val meta = trackedByUri[file.uriString]
            mergedAll[file.uriString] = if (meta != null) {
                file.copy(
                    pageCount = meta.pageCount,
                    lastReadPage = meta.lastReadPage,
                    lastOpenedMs = meta.lastOpenedMs,
                    isFavorite = meta.isFavorite,
                    isPasswordProtected = meta.isPasswordProtected,
                    isScanned = meta.isScanned
                )
            } else {
                file
            }
        }

        // Also include any persisted content:// URIs opened from picker that aren't in file scan
        for (entity in core.tracked) {
            if (!mergedAll.containsKey(entity.uriString)) {
                val uri = runCatching { Uri.parse(entity.uriString) }.getOrNull()
                if (uri != null && uri.scheme == "content") {
                    val (canRename, canDelete) = UriFileOps.queryCapabilities(getApplication(), uri)
                    mergedAll[entity.uriString] = PdfDocumentItem(
                        uriString = entity.uriString,
                        displayName = entity.displayName,
                        sizeBytes = entity.sizeBytes,
                        lastModifiedMs = entity.lastModifiedMs,
                        pageCount = entity.pageCount,
                        lastReadPage = entity.lastReadPage,
                        lastOpenedMs = entity.lastOpenedMs,
                        isFavorite = entity.isFavorite,
                        isPasswordProtected = entity.isPasswordProtected,
                        isAppManaged = entity.isAppManaged,
                        canRename = canRename,
                        canDelete = canDelete,
                        isPersistable = true,
                        isScanned = entity.isScanned
                    )
                }
            }
        }

        val allList = mergedAll.values.toList()
        val recentList = allList.filter { it.lastOpenedMs > 0L }.sortedByDescending { it.lastOpenedMs }
        val scannedList = allList.filter { it.isScanned }.sortedByDescending { it.lastModifiedMs }
        val favoriteList = allList.filter { it.isFavorite }

        val baseList = when (core.tab) {
            LibraryTab.ALL -> allList
            LibraryTab.RECENT -> recentList
            LibraryTab.SCANNED -> scannedList
            LibraryTab.FAVORITES -> favoriteList
        }

        val query = core.query.trim()
        val filtered = if (query.isEmpty()) {
            baseList
        } else {
            baseList.filter { it.displayName.contains(query, ignoreCase = true) }
        }

        val sorted = if (core.tab == LibraryTab.RECENT && query.isEmpty() && core.prefs.sortField == SortField.DATE && !core.prefs.sortAscending) {
            // Keep natural recency order in Recent tab on default Date descending sort
            filtered.sortedByDescending { it.lastOpenedMs }
        } else {
            sortItems(filtered, core.prefs.sortField, core.prefs.sortAscending)
        }

        LibraryUiState(
            activeTab = core.tab,
            searchQuery = core.query,
            sortField = core.prefs.sortField,
            sortAscending = core.prefs.sortAscending,
            hasFullStorageAccess = hasAccess,
            isScanning = scanning,
            items = sorted,
            allLibraryItems = sortItems(allList, SortField.NAME, ascending = true),
            allCount = allList.size,
            recentCount = recentList.size,
            scannedCount = scannedList.size,
            favoriteCount = favoriteList.size,
            prefs = core.prefs,
            prefsLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    init {
        refreshLibrary()
    }

    fun selectTab(tab: LibraryTab) {
        _activeTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSort(field: SortField, ascending: Boolean) {
        viewModelScope.launch {
            preferences.setSort(field, ascending)
        }
    }

    fun setThemeMode(mode: com.example.ui.theme.AppThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    fun markStorageRationaleShown() {
        viewModelScope.launch {
            preferences.markStorageRationaleShown()
        }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            preferences.markOnboardingCompleted()
        }
    }

    suspend fun registerScannedDocument(item: PdfDocumentItem) {
        repository.registerScannedDocument(item)
        refreshLibrary()
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            _hasFullStorageAccess.value = StoragePermissions.hasFullStorageAccess(ctx)
            _isScanning.value = true
            try {
                // Prune any dead/deleted/expired entries so Recent & Favorites stay clean
                repository.pruneUnreadableEntries()
                _scannedFiles.value = scanner.scanAllPdfs()
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun toggleFavorite(item: PdfDocumentItem) {
        viewModelScope.launch {
            val added = repository.toggleFavorite(item)
            _messages.emit(if (added) LibraryMessage.FAVORITE_ADDED else LibraryMessage.FAVORITE_REMOVED)
        }
    }

    fun renameDocument(item: PdfDocumentItem, newName: String) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            when (val result = UriFileOps.renameDocument(ctx, item, newName)) {
                is FileOpResult.Success -> {
                    thumbnailCache.remove(item.uriString, item.lastModifiedMs)
                    repository.migrateUri(
                        oldUri = item.uriString,
                        newUri = result.newUriString,
                        newDisplayName = result.newDisplayName,
                        newLastModifiedMs = result.newLastModifiedMs,
                        newSizeBytes = result.newSizeBytes,
                        newIsAppManaged = item.isAppManaged
                    )
                    refreshLibrary()
                    _messages.emit(LibraryMessage.RENAME_SUCCESS)
                }
                FileOpResult.Unsupported -> _messages.emit(LibraryMessage.RENAME_UNSUPPORTED)
                is FileOpResult.Failure -> _messages.emit(LibraryMessage.RENAME_FAILED)
            }
        }
    }

    fun deleteDocument(item: PdfDocumentItem) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            when (UriFileOps.deleteDocument(ctx, item)) {
                is FileOpResult.Success -> {
                    thumbnailCache.remove(item.uriString, item.lastModifiedMs)
                    repository.removeByUri(item.uriString)
                    refreshLibrary()
                    _messages.emit(LibraryMessage.DELETE_SUCCESS)
                }
                FileOpResult.Unsupported -> _messages.emit(LibraryMessage.DELETE_UNSUPPORTED)
                is FileOpResult.Failure -> _messages.emit(LibraryMessage.DELETE_FAILED)
            }
        }
    }

    suspend fun preparePickedDocument(uri: Uri): PdfDocumentItem {
        val ctx = getApplication<Application>()
        val persisted = UriFileOps.tryTakePersistableReadPermission(ctx, uri)
        val (name, size, modified) = UriFileOps.queryDisplayMeta(ctx, uri)
        val (canRename, canDelete) = UriFileOps.queryCapabilities(ctx, uri)
        val tracked = if (persisted) repository.getByUri(uri.toString()) else null
        return PdfDocumentItem(
            uriString = uri.toString(),
            displayName = name,
            sizeBytes = size,
            lastModifiedMs = modified,
            pageCount = tracked?.pageCount ?: 0,
            lastReadPage = tracked?.lastReadPage ?: 0,
            lastOpenedMs = tracked?.lastOpenedMs ?: 0L,
            isFavorite = tracked?.isFavorite ?: false,
            isPasswordProtected = tracked?.isPasswordProtected ?: false,
            isAppManaged = UriFileOps.isAppManagedUri(ctx, uri),
            canRename = canRename,
            canDelete = canDelete,
            isPersistable = persisted
        )
    }

    private fun sortItems(
        items: List<PdfDocumentItem>,
        field: SortField,
        ascending: Boolean
    ): List<PdfDocumentItem> {
        val comparator = when (field) {
            SortField.NAME -> compareBy<PdfDocumentItem> { it.displayName.lowercase() }
            SortField.DATE -> compareBy<PdfDocumentItem> { it.lastModifiedMs }
            SortField.SIZE -> compareBy<PdfDocumentItem> { it.sizeBytes }
        }
        return if (ascending) items.sortedWith(comparator) else items.sortedWith(comparator.reversed())
    }
}

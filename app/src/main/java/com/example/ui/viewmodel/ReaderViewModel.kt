package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.PdfEngine
import com.example.core.PdfOpenResult
import com.example.core.PdfSession
import com.example.core.StoragePermissions
import com.example.core.UriFileOps
import com.example.data.PdfDocumentItem
import com.example.data.ReaderScrollMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReaderErrorKind { CORRUPT, ACCESS_DENIED, OUT_OF_MEMORY }

enum class ReaderEvent {
    SAVED_TO_LIBRARY,
    SAVE_FAILED,
    FAVORITE_ADDED,
    FAVORITE_REMOVED,
    SHARE_FAILED
}

sealed interface ReaderUiState {
    data object Idle : ReaderUiState

    data class Loading(
        val displayName: String,
        val isDecrypting: Boolean = false
    ) : ReaderUiState

    data class PasswordRequired(
        val item: PdfDocumentItem,
        val isRetry: Boolean
    ) : ReaderUiState

    data class Ready(
        val item: PdfDocumentItem,
        val session: PdfSession,
        val pageCount: Int,
        val initialPage: Int,
        val currentPage: Int,
        val scrollMode: ReaderScrollMode,
        val nightMode: Boolean,
        val isPasswordProtected: Boolean,
        val showSaveToLibraryBanner: Boolean,
        val isSavingToLibrary: Boolean = false,
        val resumedFromPage: Int? = null
    ) : ReaderUiState

    data class Error(
        val displayName: String,
        val kind: ReaderErrorKind
    ) : ReaderUiState
}

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as AliPdfApp).container
    private val repository = container.repository
    private val preferences = container.preferences
    private val thumbnailCache = container.thumbnailCache

    private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Idle)
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ReaderEvent>()
    val events: SharedFlow<ReaderEvent> = _events.asSharedFlow()

    private var activeSession: PdfSession? = null
    private var currentItem: PdfDocumentItem? = null
    private var saveProgressJob: Job? = null
    private var openJob: Job? = null

    fun openDocument(item: PdfDocumentItem, password: String? = null) {
        openJob?.cancel()
        closeActiveSessionOnly()
        currentItem = item
        _uiState.value = ReaderUiState.Loading(
            displayName = item.displayName,
            isDecrypting = password != null
        )

        openJob = viewModelScope.launch {
            val ctx = getApplication<Application>()
            val uri = Uri.parse(item.uriString)
            val result = withContext(Dispatchers.IO) {
                PdfEngine.openDocument(ctx, uri, password)
            }

            when (result) {
                is PdfOpenResult.Success -> {
                    activeSession = result.session
                    val prefs = preferences.snapshot()
                    val tracked = if (item.isPersistable) {
                        repository.getByUri(item.uriString)
                    } else null

                    val savedPage = (tracked?.lastReadPage ?: item.lastReadPage)
                        .coerceIn(0, (result.pageCount - 1).coerceAtLeast(0))
                    val updatedItem = item.copy(
                        pageCount = result.pageCount,
                        lastReadPage = savedPage,
                        isFavorite = tracked?.isFavorite ?: item.isFavorite,
                        isPasswordProtected = result.isPasswordProtected
                    )
                    currentItem = updatedItem

                    // Security rule: ensure no cached thumbnail exists for password-protected PDFs
                    if (result.isPasswordProtected) {
                        thumbnailCache.remove(updatedItem.uriString, updatedItem.lastModifiedMs)
                    }

                    // Persist in Recent ONLY if the URI is persistable or saved in app library
                    if (updatedItem.isPersistable) {
                        repository.recordOpen(
                            item = updatedItem,
                            page = savedPage,
                            pageCount = result.pageCount,
                            isEncrypted = result.isPasswordProtected
                        )
                    }

                    val showSaveBanner = !updatedItem.isPersistable && !updatedItem.isAppManaged
                    _uiState.value = ReaderUiState.Ready(
                        item = updatedItem,
                        session = result.session,
                        pageCount = result.pageCount,
                        initialPage = savedPage,
                        currentPage = savedPage,
                        scrollMode = prefs.defaultScrollMode,
                        nightMode = prefs.readerNightMode,
                        isPasswordProtected = result.isPasswordProtected,
                        showSaveToLibraryBanner = showSaveBanner,
                        resumedFromPage = if (savedPage > 0) savedPage + 1 else null
                    )
                }

                is PdfOpenResult.PasswordRequired -> {
                    // Mark encrypted in repository & purge any thumbnail immediately
                    thumbnailCache.remove(item.uriString, item.lastModifiedMs)
                    if (item.isPersistable) {
                        repository.markEncrypted(item.uriString, isEncrypted = true)
                    }
                    _uiState.value = ReaderUiState.PasswordRequired(
                        item = item.copy(isPasswordProtected = true),
                        isRetry = result.isRetry
                    )
                }

                PdfOpenResult.Corrupt -> {
                    _uiState.value = ReaderUiState.Error(item.displayName, ReaderErrorKind.CORRUPT)
                }

                PdfOpenResult.AccessDenied -> {
                    _uiState.value = ReaderUiState.Error(item.displayName, ReaderErrorKind.ACCESS_DENIED)
                }

                PdfOpenResult.OutOfMemory -> {
                    _uiState.value = ReaderUiState.Error(item.displayName, ReaderErrorKind.OUT_OF_MEMORY)
                }
            }
        }
    }

    /**
     * Handles external ACTION_VIEW intents. Checks persistable permission; if absent,
     * marks isPersistable = false so it is NOT added to Recent/Favorites until saved to library.
     */
    fun openExternalUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val isPersistable = if (uri.scheme == "file") {
                StoragePermissions.isUriReadable(ctx, uri)
            } else {
                UriFileOps.tryTakePersistableReadPermission(ctx, uri)
            }
            val (name, size, modified) = withContext(Dispatchers.IO) {
                UriFileOps.queryDisplayMeta(ctx, uri)
            }
            val (canRename, canDelete) = withContext(Dispatchers.IO) {
                UriFileOps.queryCapabilities(ctx, uri)
            }
            val tracked = if (isPersistable) repository.getByUri(uri.toString()) else null
            val item = PdfDocumentItem(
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
                isPersistable = isPersistable
            )
            openDocument(item)
        }
    }

    fun submitPassword(password: String) {
        val state = _uiState.value
        val item = when (state) {
            is ReaderUiState.PasswordRequired -> state.item
            else -> currentItem ?: return
        }
        openDocument(item, password)
    }

    fun retryOpen() {
        val item = currentItem ?: return
        openDocument(item)
    }

    fun onPageChanged(pageIndex: Int) {
        val state = _uiState.value as? ReaderUiState.Ready ?: return
        val clamped = pageIndex.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        if (clamped == state.currentPage) return

        _uiState.value = state.copy(currentPage = clamped, resumedFromPage = null)

        if (!state.item.isPersistable) return
        saveProgressJob?.cancel()
        saveProgressJob = viewModelScope.launch {
            delay(350)
            repository.updateProgress(
                uriString = state.item.uriString,
                isPersistable = true,
                page = clamped,
                pageCount = state.pageCount,
                isEncrypted = state.isPasswordProtected
            )
        }
    }

    fun toggleScrollMode() {
        val state = _uiState.value as? ReaderUiState.Ready ?: return
        val next = if (state.scrollMode == ReaderScrollMode.VERTICAL) {
            ReaderScrollMode.HORIZONTAL
        } else {
            ReaderScrollMode.VERTICAL
        }
        _uiState.value = state.copy(scrollMode = next)
        viewModelScope.launch {
            preferences.setDefaultScrollMode(next)
        }
    }

    fun toggleNightMode() {
        val state = _uiState.value as? ReaderUiState.Ready ?: return
        val next = !state.nightMode
        _uiState.value = state.copy(nightMode = next)
        viewModelScope.launch {
            preferences.setReaderNightMode(next)
        }
    }

    fun toggleFavorite() {
        val state = _uiState.value as? ReaderUiState.Ready ?: return
        if (!state.item.isPersistable) return
        viewModelScope.launch {
            val isNowFav = repository.toggleFavorite(state.item)
            val updated = state.item.copy(isFavorite = isNowFav)
            currentItem = updated
            _uiState.value = state.copy(item = updated)
            _events.emit(if (isNowFav) ReaderEvent.FAVORITE_ADDED else ReaderEvent.FAVORITE_REMOVED)
        }
    }

    /**
     * Copies a non-persistable ACTION_VIEW PDF into app storage (filesDir/saved_pdfs/)
     * so it can live permanently in All Files, Recent, and Favorites.
     */
    fun saveToLibrary() {
        val state = _uiState.value as? ReaderUiState.Ready ?: return
        if (state.isSavingToLibrary || state.item.isAppManaged) return
        _uiState.value = state.copy(isSavingToLibrary = true)

        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val copied = UriFileOps.copyToLibrary(
                context = ctx,
                sourceUri = Uri.parse(state.item.uriString),
                desiredName = state.item.displayName
            )
            if (copied != null) {
                val trackedItem = copied.copy(
                    pageCount = state.pageCount,
                    lastReadPage = state.currentPage,
                    isPasswordProtected = state.isPasswordProtected
                )
                repository.recordOpen(
                    item = trackedItem,
                    page = state.currentPage,
                    pageCount = state.pageCount,
                    isEncrypted = state.isPasswordProtected
                )
                currentItem = trackedItem
                _uiState.value = state.copy(
                    item = trackedItem,
                    showSaveToLibraryBanner = false,
                    isSavingToLibrary = false
                )
                _events.emit(ReaderEvent.SAVED_TO_LIBRARY)
            } else {
                _uiState.value = state.copy(isSavingToLibrary = false)
                _events.emit(ReaderEvent.SAVE_FAILED)
            }
        }
    }

    suspend fun closeReaderAndIncrementAdCounter(): Int {
        val state = _uiState.value as? ReaderUiState.Ready
        saveProgressJob?.cancel()
        if (state != null && state.item.isPersistable) {
            repository.updateProgress(
                uriString = state.item.uriString,
                isPersistable = true,
                page = state.currentPage,
                pageCount = state.pageCount,
                isEncrypted = state.isPasswordProtected
            )
        }
        val hadActiveRead = state != null
        closeActiveSessionOnly()
        _uiState.value = ReaderUiState.Idle
        currentItem = null
        return if (hadActiveRead) {
            preferences.incrementPdfCloseCount()
        } else {
            0
        }
    }

    private fun closeActiveSessionOnly() {
        openJob?.cancel()
        saveProgressJob?.cancel()
        activeSession?.close()
        activeSession = null
    }

    override fun onCleared() {
        super.onCleared()
        closeActiveSessionOnly()
    }
}

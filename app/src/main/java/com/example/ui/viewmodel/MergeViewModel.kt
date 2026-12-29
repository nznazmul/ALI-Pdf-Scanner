package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.MergeErrorKind
import com.example.core.MergeResult
import com.example.core.MergeSourceInput
import com.example.core.PdfMergeEngine
import com.example.core.UriFileOps
import com.example.core.VerifyPasswordResult
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class MergeQueueItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val pageCount: Int = 0,
    val isEncrypted: Boolean = false,
    val isUnlocked: Boolean = false,
    // Kept strictly in memory for the current merge session; never saved to disk.
    val inMemoryPassword: String? = null,
    val isInspecting: Boolean = false,
    val isCorrupt: Boolean = false
)

sealed interface MergeDialogState {
    data object None : MergeDialogState

    data class PasswordPrompt(
        val itemId: String,
        val fileName: String,
        val isRetry: Boolean = false,
        val isVerifying: Boolean = false,
        val pendingContinueMerge: Boolean = false
    ) : MergeDialogState

    data object OutputNamePrompt : MergeDialogState

    data class Progress(
        val currentIndex: Int,
        val totalCount: Int,
        val isCombining: Boolean
    ) : MergeDialogState

    data class Success(val mergedItem: PdfDocumentItem) : MergeDialogState

    data class Error(
        val kind: MergeErrorKind,
        val fileName: String? = null,
        val itemId: String? = null
    ) : MergeDialogState
}

data class MergeUiState(
    val queue: List<MergeQueueItem> = emptyList(),
    val showLibraryPicker: Boolean = false,
    val dialogState: MergeDialogState = MergeDialogState.None,
    val duplicateSkippedCount: Int = 0
) {
    val canMerge: Boolean
        get() = queue.size >= 2 && queue.none { it.isInspecting }
    val totalKnownPages: Int
        get() = queue.sumOf { it.pageCount }
}

class MergeViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as AliPdfApp).container
    private val repository = container.repository
    val thumbnailCache = container.thumbnailCache

    private val _uiState = MutableStateFlow(MergeUiState())
    val uiState: StateFlow<MergeUiState> = _uiState.asStateFlow()

    private var mergeJob: Job? = null

    fun openLibraryPicker() {
        _uiState.update { it.copy(showLibraryPicker = true) }
    }

    fun closeLibraryPicker() {
        _uiState.update { it.copy(showLibraryPicker = false) }
    }

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val existingUris = _uiState.value.queue.map { it.uriString }.toHashSet()
            val addedItems = ArrayList<MergeQueueItem>()
            var skipped = 0

            for (uri in uris) {
                val uriStr = uri.toString()
                if (existingUris.contains(uriStr)) {
                    skipped++
                    continue
                }
                // Try keeping temporary read access safely for the merge session
                runCatching {
                    ctx.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val (name, size, modified) = UriFileOps.queryDisplayMeta(ctx, uri)
                val item = MergeQueueItem(
                    uriString = uriStr,
                    displayName = name,
                    sizeBytes = size,
                    lastModifiedMs = modified,
                    isInspecting = true
                )
                existingUris.add(uriStr)
                addedItems.add(item)
            }

            if (addedItems.isNotEmpty() || skipped > 0) {
                _uiState.update {
                    it.copy(
                        queue = it.queue + addedItems,
                        duplicateSkippedCount = skipped
                    )
                }
            }
            addedItems.forEach { inspectItem(it) }
        }
    }

    fun addLibraryItems(items: List<PdfDocumentItem>) {
        if (items.isEmpty()) {
            closeLibraryPicker()
            return
        }
        val existingUris = _uiState.value.queue.map { it.uriString }.toHashSet()
        val added = ArrayList<MergeQueueItem>()
        var skipped = 0

        for (doc in items) {
            if (existingUris.contains(doc.uriString)) {
                skipped++
                continue
            }
            existingUris.add(doc.uriString)
            added.add(
                MergeQueueItem(
                    uriString = doc.uriString,
                    displayName = doc.displayName,
                    sizeBytes = doc.sizeBytes,
                    lastModifiedMs = doc.lastModifiedMs,
                    pageCount = doc.pageCount,
                    isEncrypted = doc.isPasswordProtected,
                    isInspecting = doc.pageCount <= 0 || !doc.isPasswordProtected
                )
            )
        }

        _uiState.update {
            it.copy(
                queue = it.queue + added,
                showLibraryPicker = false,
                duplicateSkippedCount = skipped
            )
        }
        added.filter { it.isInspecting }.forEach { inspectItem(it) }
    }

    fun consumeDuplicateNotice() {
        _uiState.update { it.copy(duplicateSkippedCount = 0) }
    }

    private fun inspectItem(target: MergeQueueItem) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val uri = runCatching { Uri.parse(target.uriString) }.getOrNull() ?: return@launch
            val info = PdfMergeEngine.inspectPdf(ctx, uri)
            if (info.isEncrypted) {
                thumbnailCache.remove(target.uriString, target.lastModifiedMs)
            }
            _uiState.update { state ->
                state.copy(
                    queue = state.queue.map { row ->
                        if (row.id == target.id) {
                            row.copy(
                                pageCount = if (info.pageCount > 0) info.pageCount else row.pageCount,
                                isEncrypted = info.isEncrypted,
                                isCorrupt = info.isCorrupt || !info.isReadable,
                                isInspecting = false
                            )
                        } else {
                            row
                        }
                    }
                )
            }
        }
    }

    fun moveUp(id: String) {
        _uiState.update { state ->
            val idx = state.queue.indexOfFirst { it.id == id }
            if (idx <= 0) return@update state
            val mutable = state.queue.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx - 1, item)
            state.copy(queue = mutable)
        }
    }

    fun moveDown(id: String) {
        _uiState.update { state ->
            val idx = state.queue.indexOfFirst { it.id == id }
            if (idx < 0 || idx >= state.queue.lastIndex) return@update state
            val mutable = state.queue.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx + 1, item)
            state.copy(queue = mutable)
        }
    }

    fun removeItem(id: String) {
        _uiState.update { state ->
            val updated = state.queue.filterNot { it.id == id }
            val nextDialog = if (state.dialogState is MergeDialogState.Error && state.dialogState.itemId == id) {
                MergeDialogState.None
            } else {
                state.dialogState
            }
            state.copy(queue = updated, dialogState = nextDialog)
        }
    }

    fun clearQueue() {
        mergeJob?.cancel()
        _uiState.update {
            it.copy(
                queue = emptyList(),
                dialogState = MergeDialogState.None,
                duplicateSkippedCount = 0
            )
        }
    }

    fun promptPasswordForItem(id: String, continueMergeAfterUnlock: Boolean = false) {
        val item = _uiState.value.queue.find { it.id == id } ?: return
        _uiState.update {
            it.copy(
                dialogState = MergeDialogState.PasswordPrompt(
                    itemId = item.id,
                    fileName = item.displayName,
                    isRetry = false,
                    isVerifying = false,
                    pendingContinueMerge = continueMergeAfterUnlock
                )
            )
        }
    }

    fun submitPassword(password: String) {
        val dialog = _uiState.value.dialogState as? MergeDialogState.PasswordPrompt ?: return
        val item = _uiState.value.queue.find { it.id == dialog.itemId } ?: return
        _uiState.update { it.copy(dialogState = dialog.copy(isVerifying = true)) }

        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val uri = Uri.parse(item.uriString)
            when (val result = PdfMergeEngine.verifyPassword(ctx, uri, password)) {
                is VerifyPasswordResult.Valid -> {
                    thumbnailCache.remove(item.uriString, item.lastModifiedMs)
                    _uiState.update { state ->
                        state.copy(
                            queue = state.queue.map { row ->
                                if (row.id == item.id) {
                                    row.copy(
                                        pageCount = result.pageCount,
                                        isEncrypted = true,
                                        isUnlocked = true,
                                        inMemoryPassword = password,
                                        isCorrupt = false
                                    )
                                } else {
                                    row
                                }
                            },
                            dialogState = MergeDialogState.None
                        )
                    }
                    if (dialog.pendingContinueMerge) {
                        startMergeFlow()
                    }
                }
                VerifyPasswordResult.InvalidPassword -> {
                    _uiState.update {
                        it.copy(
                            dialogState = dialog.copy(
                                isRetry = true,
                                isVerifying = false
                            )
                        )
                    }
                }
                VerifyPasswordResult.Corrupt -> {
                    _uiState.update {
                        it.copy(
                            dialogState = MergeDialogState.Error(
                                kind = MergeErrorKind.CORRUPT_FILE,
                                fileName = item.displayName,
                                itemId = item.id
                            )
                        )
                    }
                }
                VerifyPasswordResult.AccessDenied -> {
                    _uiState.update {
                        it.copy(
                            dialogState = MergeDialogState.Error(
                                kind = MergeErrorKind.ACCESS_DENIED,
                                fileName = item.displayName,
                                itemId = item.id
                            )
                        )
                    }
                }
                VerifyPasswordResult.OutOfMemory -> {
                    _uiState.update {
                        it.copy(
                            dialogState = MergeDialogState.Error(
                                kind = MergeErrorKind.OUT_OF_MEMORY,
                                fileName = item.displayName,
                                itemId = item.id
                            )
                        )
                    }
                }
            }
        }
    }

    fun startMergeFlow() {
        val queue = _uiState.value.queue
        if (queue.size < 2) return

        // Flag any corrupt item cleanly first
        val corruptItem = queue.firstOrNull { it.isCorrupt }
        if (corruptItem != null) {
            _uiState.update {
                it.copy(
                    dialogState = MergeDialogState.Error(
                        kind = MergeErrorKind.CORRUPT_FILE,
                        fileName = corruptItem.displayName,
                        itemId = corruptItem.id
                    )
                )
            }
            return
        }

        // Prompt sequentially to unlock any encrypted item before merging
        val lockedItem = queue.firstOrNull { it.isEncrypted && !it.isUnlocked }
        if (lockedItem != null) {
            promptPasswordForItem(lockedItem.id, continueMergeAfterUnlock = true)
            return
        }

        _uiState.update { it.copy(dialogState = MergeDialogState.OutputNamePrompt) }
    }

    fun confirmMerge(outputBaseName: String) {
        val snapshot = _uiState.value.queue
        if (snapshot.size < 2) return
        val ctx = getApplication<Application>()

        mergeJob?.cancel()
        _uiState.update {
            it.copy(
                dialogState = MergeDialogState.Progress(
                    currentIndex = 1,
                    totalCount = snapshot.size,
                    isCombining = false
                )
            )
        }

        mergeJob = viewModelScope.launch {
            val sources = snapshot.map {
                MergeSourceInput(
                    uriString = it.uriString,
                    displayName = it.displayName,
                    inMemoryPassword = it.inMemoryPassword
                )
            }
            val result = PdfMergeEngine.mergePdfs(
                context = ctx,
                sources = sources,
                outputBaseName = outputBaseName
            ) { currentIdx, total, combining ->
                _uiState.update { state ->
                    if (state.dialogState is MergeDialogState.Progress) {
                        state.copy(
                            dialogState = MergeDialogState.Progress(
                                currentIndex = currentIdx,
                                totalCount = total,
                                isCombining = combining
                            )
                        )
                    } else {
                        state
                    }
                }
            }

            when (result) {
                is MergeResult.Success -> {
                    // Save merged PDF to Room so it shows immediately in Recent & All Files
                    repository.recordOpen(
                        item = result.mergedItem,
                        page = 0,
                        pageCount = result.mergedItem.pageCount,
                        isEncrypted = false
                    )
                    // Clear all in-memory passwords immediately after merge finishes
                    clearInMemoryPasswords()
                    _uiState.update {
                        it.copy(dialogState = MergeDialogState.Success(result.mergedItem))
                    }
                }
                is MergeResult.Failure -> {
                    val problemId = result.fileName?.let { name ->
                        snapshot.firstOrNull { it.displayName == name }?.id
                    }
                    _uiState.update {
                        it.copy(
                            dialogState = MergeDialogState.Error(
                                kind = result.kind,
                                fileName = result.fileName,
                                itemId = problemId
                            )
                        )
                    }
                }
            }
        }
    }

    fun cancelMerge() {
        mergeJob?.cancel()
        mergeJob = null
        _uiState.update { it.copy(dialogState = MergeDialogState.None) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(dialogState = MergeDialogState.None) }
    }

    fun clearSessionAndPasswords() {
        mergeJob?.cancel()
        mergeJob = null
        clearInMemoryPasswords()
        _uiState.value = MergeUiState()
    }

    private fun clearInMemoryPasswords() {
        _uiState.update { state ->
            state.copy(
                queue = state.queue.map {
                    it.copy(inMemoryPassword = null, isUnlocked = false)
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        mergeJob?.cancel()
        clearInMemoryPasswords()
    }
}

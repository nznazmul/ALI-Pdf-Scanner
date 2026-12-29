package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.PdfMergeEngine
import com.example.core.PdfSplitEngine
import com.example.core.RangeParseResult
import com.example.core.SplitErrorKind
import com.example.core.SplitMode
import com.example.core.SplitResult
import com.example.core.UriFileOps
import com.example.core.VerifyPasswordResult
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SplitSourceItem(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val pageCount: Int = 0,
    val isEncrypted: Boolean = false,
    val isUnlocked: Boolean = false,
    // Kept strictly in memory for this session; never persisted to disk.
    val inMemoryPassword: String? = null,
    val isInspecting: Boolean = false,
    val isCorrupt: Boolean = false
)

sealed interface SplitDialogState {
    data object None : SplitDialogState

    data class PasswordPrompt(
        val fileName: String,
        val isRetry: Boolean = false,
        val isVerifying: Boolean = false,
        val pendingContinueSplit: Boolean = false
    ) : SplitDialogState

    data class Progress(
        val currentIndex: Int,
        val totalCount: Int
    ) : SplitDialogState

    data class Success(val outputItems: List<PdfDocumentItem>) : SplitDialogState

    data class Error(val kind: SplitErrorKind) : SplitDialogState
}

data class SplitUiState(
    val source: SplitSourceItem? = null,
    val mode: SplitMode = SplitMode.EXTRACT_TO_ONE,
    val rangeInput: String = "",
    val outputPrefix: String = "",
    val showLibraryPicker: Boolean = false,
    val dialogState: SplitDialogState = SplitDialogState.None
) {
    val parseResult: RangeParseResult?
        get() {
            val src = source ?: return null
            if (src.pageCount <= 0) return null
            if (mode == SplitMode.EACH_PAGE && rangeInput.isBlank()) {
                return RangeParseResult.Valid(emptyList(), src.pageCount)
            }
            return PdfSplitEngine.parsePageRanges(rangeInput, src.pageCount)
        }

    val plannedOutputCount: Int
        get() {
            val src = source ?: return 0
            if (src.pageCount <= 0) return 0
            val parsed = parseResult
            return when {
                mode == SplitMode.EACH_PAGE && rangeInput.isBlank() -> src.pageCount
                parsed is RangeParseResult.Valid ->
                    PdfSplitEngine.computeOutputSpecs(mode, parsed.groups, src.pageCount).size
                else -> 0
            }
        }

    val canSplit: Boolean
        get() {
            val src = source ?: return false
            if (src.isInspecting || src.isCorrupt) return false
            if (src.pageCount <= 0 && !(src.isEncrypted && !src.isUnlocked)) return false
            if (src.isEncrypted && !src.isUnlocked) return true // Prompts password first
            return outputPrefix.trim().isNotEmpty() &&
                !UriFileOps.hasInvalidFileNameChars(outputPrefix.trim()) &&
                plannedOutputCount > 0
        }
}

class SplitViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as AliPdfApp).container
    private val repository = container.repository
    val thumbnailCache = container.thumbnailCache

    private val _uiState = MutableStateFlow(SplitUiState())
    val uiState: StateFlow<SplitUiState> = _uiState.asStateFlow()

    private var splitJob: Job? = null

    fun openLibraryPicker() {
        _uiState.update { it.copy(showLibraryPicker = true) }
    }

    fun closeLibraryPicker() {
        _uiState.update { it.copy(showLibraryPicker = false) }
    }

    fun selectPickedUri(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val (name, size, modified) = UriFileOps.queryDisplayMeta(ctx, uri)
            setSource(
                SplitSourceItem(
                    uriString = uri.toString(),
                    displayName = name,
                    sizeBytes = size,
                    lastModifiedMs = modified,
                    isInspecting = true
                )
            )
        }
    }

    fun selectLibraryItem(doc: PdfDocumentItem) {
        closeLibraryPicker()
        setSource(
            SplitSourceItem(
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

    private fun setSource(item: SplitSourceItem) {
        val basePrefix = item.displayName
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .ifBlank { "Document" } + "_split"

        _uiState.update {
            it.copy(
                source = item,
                rangeInput = "",
                outputPrefix = basePrefix,
                showLibraryPicker = false,
                dialogState = SplitDialogState.None
            )
        }

        if (item.isInspecting) {
            val ctx = getApplication<Application>()
            viewModelScope.launch {
                val uri = runCatching { Uri.parse(item.uriString) }.getOrNull() ?: return@launch
                val info = PdfMergeEngine.inspectPdf(ctx, uri)
                if (info.isEncrypted) {
                    thumbnailCache.remove(item.uriString, item.lastModifiedMs)
                }
                _uiState.update { state ->
                    val current = state.source ?: return@update state
                    if (current.uriString != item.uriString) return@update state
                    val updated = current.copy(
                        pageCount = if (info.pageCount > 0) info.pageCount else current.pageCount,
                        isEncrypted = info.isEncrypted,
                        isCorrupt = info.isCorrupt || !info.isReadable,
                        isInspecting = false
                    )
                    state.copy(
                        source = updated,
                        rangeInput = if (updated.pageCount > 0 && state.rangeInput.isBlank() && state.mode != SplitMode.EACH_PAGE) {
                            "1-${updated.pageCount.coerceAtMost(3)}"
                        } else {
                            state.rangeInput
                        }
                    )
                }
            }
        }
    }

    fun setMode(mode: SplitMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun updateRangeInput(value: String) {
        val allowed = value.filter { it.isDigit() || it in setOf(',', '،', '-', '–', '—', ' ') }
        _uiState.update { it.copy(rangeInput = allowed) }
    }

    fun applyQuickPreset(preset: String) {
        _uiState.update { it.copy(rangeInput = preset) }
    }

    fun updateOutputPrefix(value: String) {
        _uiState.update { it.copy(outputPrefix = value) }
    }

    fun promptPassword(continueSplitAfterUnlock: Boolean = false) {
        val src = _uiState.value.source ?: return
        _uiState.update {
            it.copy(
                dialogState = SplitDialogState.PasswordPrompt(
                    fileName = src.displayName,
                    isRetry = false,
                    isVerifying = false,
                    pendingContinueSplit = continueSplitAfterUnlock
                )
            )
        }
    }

    fun submitPassword(password: String) {
        val dialog = _uiState.value.dialogState as? SplitDialogState.PasswordPrompt ?: return
        val src = _uiState.value.source ?: return
        _uiState.update { it.copy(dialogState = dialog.copy(isVerifying = true)) }

        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val uri = Uri.parse(src.uriString)
            when (val result = PdfMergeEngine.verifyPassword(ctx, uri, password)) {
                is VerifyPasswordResult.Valid -> {
                    thumbnailCache.remove(src.uriString, src.lastModifiedMs)
                    val curMode = _uiState.value.mode
                    val curRange = _uiState.value.rangeInput
                    val hadUserRange = curMode == SplitMode.EACH_PAGE || curRange.isNotBlank()
                    _uiState.update { state ->
                        val updatedSrc = src.copy(
                            pageCount = result.pageCount,
                            isEncrypted = true,
                            isUnlocked = true,
                            inMemoryPassword = password,
                            isCorrupt = false
                        )
                        state.copy(
                            source = updatedSrc,
                            rangeInput = if (state.rangeInput.isBlank() && state.mode != SplitMode.EACH_PAGE) {
                                "1-${result.pageCount.coerceAtMost(3)}"
                            } else {
                                state.rangeInput
                            },
                            dialogState = SplitDialogState.None
                        )
                    }
                    if (dialog.pendingContinueSplit && hadUserRange) {
                        val nextState = _uiState.value
                        if (nextState.plannedOutputCount > 0) {
                            startSplit()
                        }
                    }
                }
                VerifyPasswordResult.InvalidPassword -> {
                    _uiState.update {
                        it.copy(dialogState = dialog.copy(isRetry = true, isVerifying = false))
                    }
                }
                VerifyPasswordResult.Corrupt -> {
                    _uiState.update { it.copy(dialogState = SplitDialogState.Error(SplitErrorKind.CORRUPT_FILE)) }
                }
                VerifyPasswordResult.AccessDenied -> {
                    _uiState.update { it.copy(dialogState = SplitDialogState.Error(SplitErrorKind.ACCESS_DENIED)) }
                }
                VerifyPasswordResult.OutOfMemory -> {
                    _uiState.update { it.copy(dialogState = SplitDialogState.Error(SplitErrorKind.OUT_OF_MEMORY)) }
                }
            }
        }
    }

    fun startSplit() {
        val state = _uiState.value
        val src = state.source ?: return

        if (src.isCorrupt) {
            _uiState.update { it.copy(dialogState = SplitDialogState.Error(SplitErrorKind.CORRUPT_FILE)) }
            return
        }
        if (src.isEncrypted && !src.isUnlocked) {
            promptPassword(continueSplitAfterUnlock = true)
            return
        }

        val groups = if (state.mode == SplitMode.EACH_PAGE && state.rangeInput.isBlank()) {
            emptyList()
        } else {
            val parsed = PdfSplitEngine.parsePageRanges(state.rangeInput, src.pageCount)
            if (parsed !is RangeParseResult.Valid) return
            parsed.groups
        }

        val totalOutputs = PdfSplitEngine.computeOutputSpecs(state.mode, groups, src.pageCount).size
        if (totalOutputs <= 0) {
            _uiState.update { it.copy(dialogState = SplitDialogState.Error(SplitErrorKind.NO_PAGES_SELECTED)) }
            return
        }

        val ctx = getApplication<Application>()
        splitJob?.cancel()
        _uiState.update {
            it.copy(dialogState = SplitDialogState.Progress(currentIndex = 1, totalCount = totalOutputs))
        }

        splitJob = viewModelScope.launch {
            val result = PdfSplitEngine.splitPdf(
                context = ctx,
                uriString = src.uriString,
                inMemoryPassword = src.inMemoryPassword,
                mode = state.mode,
                groups = groups,
                outputPrefix = state.outputPrefix.trim().ifBlank { "Split" }
            ) { idx, total ->
                _uiState.update { cur ->
                    if (cur.dialogState is SplitDialogState.Progress) {
                        cur.copy(dialogState = SplitDialogState.Progress(idx, total))
                    } else cur
                }
            }

            when (result) {
                is SplitResult.Success -> {
                    for (item in result.outputItems) {
                        repository.recordOpen(
                            item = item,
                            page = 0,
                            pageCount = item.pageCount,
                            isEncrypted = false
                        )
                    }
                    clearInMemoryPassword()
                    _uiState.update {
                        it.copy(dialogState = SplitDialogState.Success(result.outputItems))
                    }
                }
                is SplitResult.Failure -> {
                    _uiState.update {
                        it.copy(dialogState = SplitDialogState.Error(result.kind))
                    }
                }
            }
        }
    }

    fun cancelSplit() {
        splitJob?.cancel()
        splitJob = null
        _uiState.update { it.copy(dialogState = SplitDialogState.None) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(dialogState = SplitDialogState.None) }
    }

    fun clearSource() {
        splitJob?.cancel()
        splitJob = null
        clearInMemoryPassword()
        _uiState.value = SplitUiState()
    }

    fun clearSessionAndPasswords() {
        splitJob?.cancel()
        splitJob = null
        clearInMemoryPassword()
        _uiState.value = SplitUiState()
    }

    private fun clearInMemoryPassword() {
        _uiState.update { state ->
            state.copy(
                source = state.source?.copy(inMemoryPassword = null, isUnlocked = false)
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        splitJob?.cancel()
        clearInMemoryPassword()
    }
}

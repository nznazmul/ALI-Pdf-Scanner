package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.ImagePdfEngine
import com.example.core.ImagePdfPageInput
import com.example.core.ImagePdfPageSize
import com.example.core.ImagePdfQuality
import com.example.core.NormalizedCrop
import com.example.core.PdfBuildResult
import com.example.core.PdfEngine
import com.example.core.ScanCoordinator
import com.example.core.ScanFilter
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class CapturedScanPage(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val rotationDegrees: Int = 0,
    val filter: ScanFilter = ScanFilter.ENHANCED,
    val crop: NormalizedCrop = NormalizedCrop()
)

data class CameraScanUiState(
    val pages: List<CapturedScanPage> = emptyList(),
    val selectedPageId: String? = null,
    val isReviewMode: Boolean = false,
    val outputName: String = "",
    val isSaving: Boolean = false,
    val saveCurrent: Int = 0,
    val saveTotal: Int = 0,
    val savedDocument: PdfDocumentItem? = null,
    val errorKey: String? = null
)

class CameraScanViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as AliPdfApp).container.repository
    private var sessionDir: File? = null

    private val _uiState = MutableStateFlow(
        CameraScanUiState(outputName = ScanCoordinator.defaultScanFileName("Scan").removeSuffix(".pdf"))
    )
    val uiState: StateFlow<CameraScanUiState> = _uiState.asStateFlow()

    fun getOrCreateSessionDir(): File {
        val existing = sessionDir
        if (existing != null && existing.exists()) return existing
        val dir = File(PdfEngine.decryptedDir(getApplication()), "camscan_${UUID.randomUUID()}")
        dir.mkdirs()
        sessionDir = dir
        return dir
    }

    fun addCapturedFile(file: File) {
        if (!file.exists() || file.length() <= 0L) return
        val newPage = CapturedScanPage(uriString = Uri.fromFile(file).toString())
        _uiState.update { state ->
            state.copy(
                pages = state.pages + newPage,
                selectedPageId = newPage.id,
                errorKey = null
            )
        }
    }

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val added = uris.map { CapturedScanPage(uriString = it.toString()) }
        _uiState.update { state ->
            state.copy(
                pages = state.pages + added,
                selectedPageId = added.last().id,
                errorKey = null
            )
        }
    }

    fun openReview() {
        _uiState.update { state ->
            if (state.pages.isEmpty()) state
            else state.copy(
                isReviewMode = true,
                selectedPageId = state.selectedPageId ?: state.pages.lastOrNull()?.id
            )
        }
    }

    fun backToCamera() {
        _uiState.update { it.copy(isReviewMode = false) }
    }

    fun selectPage(id: String) {
        _uiState.update { it.copy(selectedPageId = id) }
    }

    fun rotateSelected() {
        _uiState.update { state ->
            val targetId = state.selectedPageId ?: return@update state
            state.copy(
                pages = state.pages.map { page ->
                    if (page.id == targetId) page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
                    else page
                }
            )
        }
    }

    fun setFilterForSelected(filter: ScanFilter) {
        _uiState.update { state ->
            val targetId = state.selectedPageId ?: return@update state
            state.copy(
                pages = state.pages.map { page ->
                    if (page.id == targetId) page.copy(filter = filter) else page
                }
            )
        }
    }

    fun applyFilterToAll(filter: ScanFilter) {
        _uiState.update { state ->
            state.copy(pages = state.pages.map { it.copy(filter = filter) })
        }
    }

    fun updateCropForSelected(crop: NormalizedCrop) {
        _uiState.update { state ->
            val targetId = state.selectedPageId ?: return@update state
            val safe = crop.clamped()
            state.copy(
                pages = state.pages.map { page ->
                    if (page.id == targetId) page.copy(crop = safe) else page
                }
            )
        }
    }

    fun removePage(id: String) {
        _uiState.update { state ->
            val updated = state.pages.filterNot { it.id == id }
            val nextSelected = if (state.selectedPageId == id) updated.lastOrNull()?.id else state.selectedPageId
            state.copy(
                pages = updated,
                selectedPageId = nextSelected,
                isReviewMode = if (updated.isEmpty()) false else state.isReviewMode
            )
        }
    }

    fun moveSelected(delta: Int) {
        _uiState.update { state ->
            val id = state.selectedPageId ?: return@update state
            val idx = state.pages.indexOfFirst { it.id == id }
            val target = idx + delta
            if (idx < 0 || target !in state.pages.indices) return@update state
            val mutable = state.pages.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(target, item)
            state.copy(pages = mutable)
        }
    }

    fun updateOutputName(name: String) {
        _uiState.update { it.copy(outputName = name) }
    }

    fun saveAsPdf() {
        val snapshot = _uiState.value
        if (snapshot.pages.isEmpty() || snapshot.isSaving) return
        val outName = snapshot.outputName.trim().ifBlank {
            ScanCoordinator.defaultScanFileName("Scan").removeSuffix(".pdf")
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, saveCurrent = 0, saveTotal = snapshot.pages.size, errorKey = null)
            }
            val result = ImagePdfEngine.buildPdfFromImages(
                context = getApplication(),
                pages = snapshot.pages.map {
                    ImagePdfPageInput(
                        uriString = it.uriString,
                        rotationDegrees = it.rotationDegrees,
                        filter = it.filter,
                        crop = it.crop
                    )
                },
                outputBaseName = outName,
                pageSize = ImagePdfPageSize.A4,
                quality = ImagePdfQuality.BALANCED,
                isScanned = true,
                onProgress = { cur, total ->
                    _uiState.update { it.copy(saveCurrent = cur, saveTotal = total) }
                }
            )
            when (result) {
                is PdfBuildResult.Success -> {
                    repository.registerScannedDocument(result.document)
                    _uiState.update {
                        it.copy(isSaving = false, savedDocument = result.document, errorKey = null)
                    }
                }
                PdfBuildResult.OutOfMemory -> {
                    _uiState.update { it.copy(isSaving = false, errorKey = "oom") }
                }
                PdfBuildResult.NoValidImages, PdfBuildResult.Failed -> {
                    _uiState.update { it.copy(isSaving = false, errorKey = "failed") }
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorKey = null) }
    }

    fun clearSession() {
        sessionDir?.let { dir -> runCatching { dir.deleteRecursively() } }
        sessionDir = null
        _uiState.value = CameraScanUiState(
            outputName = ScanCoordinator.defaultScanFileName("Scan").removeSuffix(".pdf")
        )
    }

    override fun onCleared() {
        super.onCleared()
        sessionDir?.let { dir -> runCatching { dir.deleteRecursively() } }
        sessionDir = null
    }
}

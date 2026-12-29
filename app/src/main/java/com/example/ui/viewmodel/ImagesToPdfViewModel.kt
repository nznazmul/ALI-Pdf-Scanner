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
import com.example.core.PdfBuildResult
import com.example.core.ScanCoordinator
import com.example.core.ScanFilter
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PickedImageEntry(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val rotationDegrees: Int = 0
)

data class ImagesToPdfUiState(
    val images: List<PickedImageEntry> = emptyList(),
    val pageSize: ImagePdfPageSize = ImagePdfPageSize.A4,
    val quality: ImagePdfQuality = ImagePdfQuality.BALANCED,
    val outputName: String = "",
    val isSaving: Boolean = false,
    val saveCurrent: Int = 0,
    val saveTotal: Int = 0,
    val savedDocument: PdfDocumentItem? = null,
    val errorKey: String? = null
)

class ImagesToPdfViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as AliPdfApp).container.repository

    private val _uiState = MutableStateFlow(
        ImagesToPdfUiState(outputName = ScanCoordinator.defaultScanFileName("Images").removeSuffix(".pdf"))
    )
    val uiState: StateFlow<ImagesToPdfUiState> = _uiState.asStateFlow()

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingSet = _uiState.value.images.map { it.uriString }.toSet()
        val additions = uris.map { it.toString() }
            .filterNot { it in existingSet }
            .map { PickedImageEntry(uriString = it) }
        if (additions.isNotEmpty()) {
            _uiState.update { it.copy(images = it.images + additions, errorKey = null) }
        }
    }

    fun moveUp(id: String) {
        move(id, -1)
    }

    fun moveDown(id: String) {
        move(id, 1)
    }

    private fun move(id: String, delta: Int) {
        _uiState.update { state ->
            val idx = state.images.indexOfFirst { it.id == id }
            val dest = idx + delta
            if (idx < 0 || dest !in state.images.indices) return@update state
            val list = state.images.toMutableList()
            val item = list.removeAt(idx)
            list.add(dest, item)
            state.copy(images = list)
        }
    }

    fun rotate(id: String) {
        _uiState.update { state ->
            state.copy(
                images = state.images.map {
                    if (it.id == id) it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) else it
                }
            )
        }
    }

    fun remove(id: String) {
        _uiState.update { state ->
            state.copy(images = state.images.filterNot { it.id == id })
        }
    }

    fun setPageSize(size: ImagePdfPageSize) {
        _uiState.update { it.copy(pageSize = size) }
    }

    fun setQuality(quality: ImagePdfQuality) {
        _uiState.update { it.copy(quality = quality) }
    }

    fun updateOutputName(name: String) {
        _uiState.update { it.copy(outputName = name) }
    }

    fun convertToPdf() {
        val state = _uiState.value
        if (state.images.isEmpty() || state.isSaving) return
        val outName = state.outputName.trim().ifBlank {
            ScanCoordinator.defaultScanFileName("Images").removeSuffix(".pdf")
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSaving = true, saveCurrent = 0, saveTotal = state.images.size, errorKey = null)
            }
            val result = ImagePdfEngine.buildPdfFromImages(
                context = getApplication(),
                pages = state.images.map {
                    ImagePdfPageInput(
                        uriString = it.uriString,
                        rotationDegrees = it.rotationDegrees,
                        filter = ScanFilter.ORIGINAL
                    )
                },
                outputBaseName = outName,
                pageSize = state.pageSize,
                quality = state.quality,
                isScanned = true,
                onProgress = { cur, total ->
                    _uiState.update { it.copy(saveCurrent = cur, saveTotal = total) }
                }
            )
            when (result) {
                is PdfBuildResult.Success -> {
                    repository.registerScannedDocument(result.document)
                    _uiState.update { it.copy(isSaving = false, savedDocument = result.document) }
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

    fun reset() {
        _uiState.value = ImagesToPdfUiState(
            outputName = ScanCoordinator.defaultScanFileName("Images").removeSuffix(".pdf")
        )
    }
}

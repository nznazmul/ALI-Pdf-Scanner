package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.IdCardPdfEngine
import com.example.core.PdfBuildResult
import com.example.core.ScanCoordinator
import com.example.core.ScanFilter
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IdCardUiState(
    val frontUriString: String? = null,
    val backUriString: String? = null,
    val stackedVertically: Boolean = true,
    val filter: ScanFilter = ScanFilter.ENHANCED,
    val outputName: String = "",
    val isSaving: Boolean = false,
    val savedDocument: PdfDocumentItem? = null,
    val errorKey: String? = null
)

class IdCardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as AliPdfApp).container.repository

    private val _uiState = MutableStateFlow(
        IdCardUiState(outputName = ScanCoordinator.defaultScanFileName("IDCard").removeSuffix(".pdf"))
    )
    val uiState: StateFlow<IdCardUiState> = _uiState.asStateFlow()

    fun setFrontUri(uriString: String) {
        _uiState.update { it.copy(frontUriString = uriString, errorKey = null) }
    }

    fun setBackUri(uriString: String) {
        _uiState.update { it.copy(backUriString = uriString, errorKey = null) }
    }

    fun swapSides() {
        _uiState.update {
            it.copy(frontUriString = it.backUriString, backUriString = it.frontUriString)
        }
    }

    fun setStackedVertically(stacked: Boolean) {
        _uiState.update { it.copy(stackedVertically = stacked) }
    }

    fun setFilter(filter: ScanFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun updateOutputName(name: String) {
        _uiState.update { it.copy(outputName = name) }
    }

    fun savePdf() {
        val state = _uiState.value
        val front = state.frontUriString ?: return
        val back = state.backUriString ?: return
        if (state.isSaving) return
        val outName = state.outputName.trim().ifBlank {
            ScanCoordinator.defaultScanFileName("IDCard").removeSuffix(".pdf")
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorKey = null) }
            val result = IdCardPdfEngine.buildIdCardPdf(
                context = getApplication(),
                frontUriString = front,
                backUriString = back,
                outputBaseName = outName,
                filter = state.filter,
                stackedVertically = state.stackedVertically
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
        _uiState.value = IdCardUiState(
            outputName = ScanCoordinator.defaultScanFileName("IDCard").removeSuffix(".pdf")
        )
    }
}

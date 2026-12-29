package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AliPdfApp
import com.example.core.ImagePdfEngine
import com.example.core.OcrEngine
import com.example.core.OcrResult
import com.example.core.PdfBuildResult
import com.example.core.ScanCoordinator
import com.example.data.PdfDocumentItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OcrUiState(
    val sourceUriString: String? = null,
    val extractedText: String = "",
    val isRecognizing: Boolean = false,
    val isSavingPdf: Boolean = false,
    val savedDocument: PdfDocumentItem? = null,
    val statusKey: String? = null // "empty", "failed", "save_failed"
)

class OcrViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as AliPdfApp).container.repository

    private val _uiState = MutableStateFlow(OcrUiState())
    val uiState: StateFlow<OcrUiState> = _uiState.asStateFlow()

    fun processImageUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    sourceUriString = uri.toString(),
                    extractedText = "",
                    isRecognizing = true,
                    savedDocument = null,
                    statusKey = null
                )
            }
            when (val result = OcrEngine.recognizeTextFromUri(getApplication(), uri)) {
                is OcrResult.Success -> {
                    _uiState.update {
                        it.copy(
                            extractedText = result.text,
                            isRecognizing = false,
                            statusKey = null
                        )
                    }
                }
                OcrResult.Empty -> {
                    _uiState.update {
                        it.copy(isRecognizing = false, statusKey = "empty")
                    }
                }
                OcrResult.Failed -> {
                    _uiState.update {
                        it.copy(isRecognizing = false, statusKey = "failed")
                    }
                }
            }
        }
    }

    fun updateText(newText: String) {
        _uiState.update { it.copy(extractedText = newText) }
    }

    fun saveAsPdf(title: String) {
        val text = _uiState.value.extractedText.trim()
        if (text.isEmpty() || _uiState.value.isSavingPdf) return
        val baseName = ScanCoordinator.defaultScanFileName("OCR").removeSuffix(".pdf")
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPdf = true, statusKey = null) }
            when (
                val result = ImagePdfEngine.buildPdfFromText(
                    context = getApplication(),
                    title = title,
                    bodyText = text,
                    outputBaseName = baseName
                )
            ) {
                is PdfBuildResult.Success -> {
                    repository.registerScannedDocument(result.document)
                    _uiState.update {
                        it.copy(isSavingPdf = false, savedDocument = result.document)
                    }
                }
                else -> {
                    _uiState.update {
                        it.copy(isSavingPdf = false, statusKey = "save_failed")
                    }
                }
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusKey = null) }
    }

    fun reset() {
        _uiState.value = OcrUiState()
    }
}

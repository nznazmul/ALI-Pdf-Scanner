package com.example.core

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

sealed interface OcrResult {
    data class Success(val text: String) : OcrResult
    data object Empty : OcrResult
    data object Failed : OcrResult
}

/**
 * Offline on-device text recognition powered by Google ML Kit Text Recognition v2 (Latin script).
 * Note: Bengali script is not natively bundled in ML Kit's offline on-device OCR model.
 */
object OcrEngine {

    suspend fun recognizeTextFromUri(context: Context, uri: Uri): OcrResult = withContext(Dispatchers.IO) {
        val bitmap = ImagePdfEngine.decodeSampledBitmap(context, uri, maxSidePx = 2000)
            ?: return@withContext OcrResult.Failed
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognized = suspendCancellableCoroutine<String?> { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        if (cont.isActive) cont.resume(visionText.text)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
            when {
                recognized == null -> OcrResult.Failed
                recognized.isBlank() -> OcrResult.Empty
                else -> OcrResult.Success(recognized.trim())
            }
        } catch (_: Throwable) {
            OcrResult.Failed
        } finally {
            runCatching { recognizer.close() }
            runCatching { bitmap.recycle() }
        }
    }
}

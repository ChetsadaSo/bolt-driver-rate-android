package com.chetsada.boltrate.recognition

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

class MlKitOcrEngine : AutoCloseable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(bitmap: Bitmap): List<OcrElement> = suspendCancellableCoroutine { continuation ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (!continuation.isActive) return@addOnSuccessListener
                val width = bitmap.width.toFloat().coerceAtLeast(1f)
                val height = bitmap.height.toFloat().coerceAtLeast(1f)
                val elements = result.textBlocks.flatMap { block ->
                    block.lines.mapNotNull { line ->
                        val box = line.boundingBox ?: return@mapNotNull null
                        OcrElement(
                            text = line.text,
                            bounds = NormalizedRect(
                                left = (box.left / width).coerceIn(0f, 1f),
                                top = (box.top / height).coerceIn(0f, 1f),
                                right = (box.right / width).coerceIn(0f, 1f),
                                bottom = (box.bottom / height).coerceIn(0f, 1f),
                            ),
                            confidence = normalizeConfidence(line.confidence),
                        )
                    }
                }
                continuation.resume(elements)
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
            .addOnCanceledListener { continuation.cancel() }
    }

    override fun close() {
        recognizer.close()
    }

    companion object {
        internal fun normalizeConfidence(value: Float): Float =
            value.takeIf { it.isFinite() && it in 0f..1f } ?: 0f
    }
}

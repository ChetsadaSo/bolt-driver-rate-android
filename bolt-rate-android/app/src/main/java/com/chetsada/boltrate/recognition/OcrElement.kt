package com.chetsada.boltrate.recognition

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerY: Float get() = (top + bottom) / 2f
}

data class OcrElement(
    val text: String,
    val bounds: NormalizedRect,
    val confidence: Float,
)

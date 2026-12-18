package com.chetsada.boltrate.overlay

import kotlin.math.roundToInt

data class IntPoint(val x: Int, val y: Int)
data class IntSize(val width: Int, val height: Int)
data class IntRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

object SafeRail {
    private const val HORIZONTAL_INSET = 8
    private const val SAFE_TOP_FRACTION = .20f
    private const val SAFE_BOTTOM_FRACTION = .70f

    fun clamp(point: IntPoint, displayBounds: IntRect, overlaySize: IntSize): IntPoint {
        val leftX = displayBounds.left + HORIZONTAL_INSET
        val rightX = (displayBounds.right - overlaySize.width - HORIZONTAL_INSET)
            .coerceAtLeast(leftX)
        val displayMiddle = displayBounds.left + displayBounds.width / 2
        val x = if (point.x + overlaySize.width / 2 < displayMiddle) leftX else rightX

        val minY = displayBounds.top + (displayBounds.height * SAFE_TOP_FRACTION).roundToInt()
        val maxY = displayBounds.top +
            (displayBounds.height * SAFE_BOTTOM_FRACTION).roundToInt() - overlaySize.height
        val y = if (maxY < minY) {
            displayBounds.top + (displayBounds.height - overlaySize.height).coerceAtLeast(0) / 2
        } else {
            point.y.coerceIn(minY, maxY)
        }

        return IntPoint(x, y)
    }
}

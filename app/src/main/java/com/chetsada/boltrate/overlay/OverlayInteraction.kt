package com.chetsada.boltrate.overlay

import com.chetsada.boltrate.domain.OfferValues
import kotlin.math.abs

enum class OverlayGestureAction {
    SHORT_TAP,
    LONG_PRESS,
}

class OverlayGestureDetector(private val touchSlop: Float) {
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false

    var isDragging: Boolean = false
        private set

    fun onDown(x: Float, y: Float) {
        downX = x
        downY = y
        isDragging = false
        longPressed = false
    }

    fun onMove(x: Float, y: Float) {
        if (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop) {
            isDragging = true
        }
    }

    fun onLongPress(): OverlayGestureAction? {
        if (isDragging || longPressed) return null
        longPressed = true
        return OverlayGestureAction.LONG_PRESS
    }

    fun onUp(): OverlayGestureAction? = when {
        isDragging || longPressed -> null
        else -> OverlayGestureAction.SHORT_TAP
    }
}

class OverlayInteractionRouter(
    private val onAnalyze: () -> Unit,
    private val onEdit: (OfferValues) -> Unit,
) {
    private var lastValues: OfferValues? = null

    fun remember(values: OfferValues) {
        lastValues = values
    }

    fun onShortTap() {
        onAnalyze()
    }

    fun onLongPress(): Boolean {
        val values = lastValues ?: return false
        onEdit(values)
        return true
    }
}

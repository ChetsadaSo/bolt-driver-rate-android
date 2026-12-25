package com.chetsada.boltrate.overlay

import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateResult

sealed interface OverlayMode {
    data object Idle : OverlayMode
    data object Hidden : OverlayMode
    data object Analysing : OverlayMode
    data class Result(
        val result: RateResult,
        val values: OfferValues,
        val expiresAtMillis: Long,
    ) : OverlayMode
    data class Error(val message: String) : OverlayMode
    data class Review(val values: OfferValues) : OverlayMode
    data class Correction(val values: OfferValues) : OverlayMode
}

class OverlayStateMachine {
    var mode: OverlayMode = OverlayMode.Idle
        private set

    fun hideForCapture() {
        mode = OverlayMode.Hidden
    }

    fun showAnalysing() {
        mode = OverlayMode.Analysing
    }

    fun showResult(
        result: RateResult,
        values: OfferValues,
        nowMillis: Long,
        durationMillis: Long,
    ) {
        mode = OverlayMode.Result(result, values, nowMillis + durationMillis)
    }

    fun showError(message: String) {
        mode = OverlayMode.Error(message)
    }

    fun showReview(values: OfferValues) {
        mode = OverlayMode.Review(values)
    }

    fun showCorrection(values: OfferValues) {
        mode = OverlayMode.Correction(values)
    }

    fun tick(nowMillis: Long) {
        val current = mode
        if (current is OverlayMode.Result && nowMillis >= current.expiresAtMillis) collapse()
    }

    fun collapse() {
        mode = OverlayMode.Idle
    }
}

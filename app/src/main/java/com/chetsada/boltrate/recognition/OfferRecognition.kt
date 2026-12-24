package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues

sealed interface OfferRecognition {
    data class Recognized(
        val values: OfferValues,
        val confidence: Float,
    ) : OfferRecognition

    data class NeedsReview(
        val suggestion: OfferValues?,
        val reason: String,
    ) : OfferRecognition

    data class NotFound(val reason: String) : OfferRecognition
}

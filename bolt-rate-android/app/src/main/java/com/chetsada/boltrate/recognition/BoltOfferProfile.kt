package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal

class BoltOfferProfile : OfferProfile {
    override fun recognize(elements: List<OcrElement>): OfferRecognition {
        val fareCandidates = elements.mapNotNull { element ->
            val value = NumericNormalizer.parseCurrency(element.text) ?: return@mapNotNull null
            if (element.bounds.top < MIN_CARD_TOP || value <= BigDecimal.ZERO) return@mapNotNull null
            FareCandidate(element, value, fareScore(element))
        }.sortedByDescending { it.score }

        val bestFare = fareCandidates.firstOrNull()
            ?: return OfferRecognition.NotFound("fare_not_found")

        val distances = elements.mapNotNull { element ->
            val value = NumericNormalizer.parseDistance(element.text) ?: return@mapNotNull null
            if (value < BigDecimal.ZERO || element.bounds.centerY <= bestFare.element.bounds.bottom + ROW_GAP) {
                return@mapNotNull null
            }
            if (element.bounds.top > CARD_BOTTOM) return@mapNotNull null
            DistanceCandidate(element, value)
        }.sortedBy { it.element.bounds.centerY }

        val suggestion = distances.takeIf { it.size >= 2 }?.let {
            OfferValues(
                fare = bestFare.value,
                pickupKm = it[0].value,
                tripKm = it[1].value,
                explicitTotalKm = null,
            )
        }

        val secondFare = fareCandidates.getOrNull(1)
        if (secondFare != null && bestFare.score - secondFare.score < FARE_WIN_MARGIN) {
            return OfferRecognition.NeedsReview(suggestion, "ambiguous_fare")
        }
        if (distances.size < 2) {
            return OfferRecognition.NeedsReview(suggestion, "distance_rows_missing")
        }
        if (distances.size > 2) {
            return OfferRecognition.NeedsReview(suggestion, "ambiguous_distance_rows")
        }

        val confidence = minOf(
            bestFare.element.confidence,
            distances[0].element.confidence,
            distances[1].element.confidence,
        )
        if (confidence < MIN_CONFIDENCE) {
            return OfferRecognition.NeedsReview(suggestion, "low_ocr_confidence")
        }

        return OfferRecognition.Recognized(
            values = requireNotNull(suggestion),
            confidence = confidence,
        )
    }

    private fun fareScore(element: OcrElement): Float =
        element.confidence + element.bounds.height * 4f + element.bounds.width * .2f

    private data class FareCandidate(
        val element: OcrElement,
        val value: BigDecimal,
        val score: Float,
    )

    private data class DistanceCandidate(
        val element: OcrElement,
        val value: BigDecimal,
    )

    private companion object {
        const val MIN_CARD_TOP = .45f
        const val CARD_BOTTOM = .94f
        const val ROW_GAP = .025f
        const val FARE_WIN_MARGIN = .08f
        const val MIN_CONFIDENCE = .65f
    }
}

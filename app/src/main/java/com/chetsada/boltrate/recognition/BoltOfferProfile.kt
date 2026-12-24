package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal

class BoltOfferProfile : OfferProfile {
    override fun recognize(elements: List<OcrElement>): OfferRecognition {
        val allCurrency = elements.flatMap { element ->
            val marked = NumericNormalizer.findCurrencyTokens(element.text)
            if (marked.isNotEmpty()) {
                marked.map { FareCandidate(element, it, structuralFallback = false) }
            } else if (
                element.bounds.top >= MIN_STRUCTURAL_FARE_TOP &&
                element.bounds.left <= MAX_STRUCTURAL_FARE_LEFT &&
                element.bounds.height >= MIN_STRUCTURAL_FARE_HEIGHT &&
                NumericNormalizer.parseDistance(element.text) == null
            ) {
                NumericNormalizer.findStandaloneDecimalTokens(element.text)
                    .map { FareCandidate(element, it, structuralFallback = true) }
            } else {
                emptyList()
            }
        }.filter { it.element.bounds.top >= MIN_CARD_TOP && it.token.value > BigDecimal.ZERO }

        val fareCandidates = allCurrency.filterNot { it.token.promotional }
        if (fareCandidates.isEmpty()) {
            return if (allCurrency.any { it.token.promotional }) {
                OfferRecognition.NeedsReview(null, "promotional_fare_only")
            } else {
                OfferRecognition.NotFound("fare_not_found")
            }
        }

        val distanceCandidates = elements.mapNotNull { element ->
            val value = NumericNormalizer.parseDistance(element.text) ?: return@mapNotNull null
            if (value < BigDecimal.ZERO || element.bounds.top > CARD_BOTTOM) return@mapNotNull null
            DistanceCandidate(element, value)
        }.sortedBy { it.element.bounds.centerY }

        val groups = fareCandidates.map { fare ->
            val nextFareTop = fareCandidates
                .map { it.element.bounds.top }
                .filter { it > fare.element.bounds.bottom + ROW_GAP }
                .minOrNull()
            val groupBottom = minOf(
                CARD_BOTTOM,
                fare.element.bounds.bottom + MAX_GROUP_HEIGHT,
                nextFareTop?.minus(ROW_GAP) ?: CARD_BOTTOM,
            )
            val distances = distanceCandidates.filter {
                it.element.bounds.centerY > fare.element.bounds.bottom + ROW_GAP &&
                    it.element.bounds.top <= groupBottom
            }
            OfferGroup(fare, distances)
        }

        val coherent = groups.filter { it.distances.size == 2 }
        if (coherent.size > 1) {
            return OfferRecognition.NeedsReview(coherent.maxBy { it.score }.values(), "ambiguous_offer_groups")
        }

        val selected = coherent.singleOrNull()
            ?: groups.maxByOrNull { it.score }
            ?: return OfferRecognition.NotFound("offer_not_found")
        val suggestion = selected.valuesOrNull()

        if (selected.distances.size < 2) {
            return OfferRecognition.NeedsReview(suggestion, "distance_rows_missing")
        }
        if (selected.distances.size > 2) {
            return OfferRecognition.NeedsReview(suggestion, "ambiguous_distance_rows")
        }
        if (!selected.fare.token.markerCertain && !selected.fare.structuralFallback) {
            return OfferRecognition.NeedsReview(suggestion, "uncertain_currency_marker")
        }

        val confidence = minOf(
            selected.fare.element.confidence,
            selected.distances[0].element.confidence,
            selected.distances[1].element.confidence,
        )
        if (confidence < MIN_CONFIDENCE) {
            return OfferRecognition.NeedsReview(suggestion, "low_ocr_confidence")
        }

        return OfferRecognition.Recognized(requireNotNull(suggestion), confidence)
    }

    private data class FareCandidate(
        val element: OcrElement,
        val token: CurrencyToken,
        val structuralFallback: Boolean,
    ) {
        val score: Float = element.confidence + element.bounds.height * 4f
    }

    private data class DistanceCandidate(
        val element: OcrElement,
        val value: BigDecimal,
    )

    private data class OfferGroup(
        val fare: FareCandidate,
        val distances: List<DistanceCandidate>,
    ) {
        val score: Float = fare.score + distances.take(2).sumOf { it.element.confidence.toDouble() }.toFloat()

        fun valuesOrNull(): OfferValues? = distances.takeIf { it.size >= 2 }?.let {
            OfferValues(fare.token.value, it[0].value, it[1].value, null)
        }

        fun values(): OfferValues = requireNotNull(valuesOrNull())
    }

    private companion object {
        const val MIN_CARD_TOP = .42f
        const val MIN_STRUCTURAL_FARE_TOP = .50f
        const val MAX_STRUCTURAL_FARE_LEFT = .30f
        const val MIN_STRUCTURAL_FARE_HEIGHT = .025f
        const val CARD_BOTTOM = .94f
        const val ROW_GAP = .02f
        const val MAX_GROUP_HEIGHT = .28f
        const val MIN_CONFIDENCE = .50f
    }
}

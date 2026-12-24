package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal

class BoltOfferProfile : OfferProfile {
    override fun recognize(elements: List<OcrElement>): OfferRecognition {
        val distanceCandidates = elements.mapNotNull { element ->
            val value = NumericNormalizer.parseDistance(element.text) ?: return@mapNotNull null
            if (value < BigDecimal.ZERO) return@mapNotNull null
            DistanceCandidate(element, value)
        }.sortedBy { it.element.bounds.centerY }
        val largestDistanceText = distanceCandidates.maxOfOrNull { it.element.bounds.height } ?: 0f

        val allCurrency = elements.flatMap { element ->
            val marked = NumericNormalizer.findCurrencyTokens(element.text)
            if (marked.isNotEmpty()) {
                marked.map { FareCandidate(element, it, structuralFallback = false) }
            } else if (
                NumericNormalizer.parseDistance(element.text) == null &&
                element.bounds.height >= largestDistanceText * FARE_TO_DISTANCE_HEIGHT_RATIO
            ) {
                NumericNormalizer.findStandaloneDecimalTokens(element.text)
                    .map { FareCandidate(element, it, structuralFallback = true) }
            } else {
                emptyList()
            }
        }.filter { it.token.value > BigDecimal.ZERO }

        val fareCandidates = allCurrency.filterNot { it.token.promotional }
        if (fareCandidates.isEmpty()) {
            return if (allCurrency.any { it.token.promotional }) {
                OfferRecognition.NeedsReview(null, "promotional_fare_only")
            } else {
                OfferRecognition.NotFound("fare_not_found")
            }
        }

        val groups = fareCandidates.map { fare ->
            val nextFareY = fareCandidates
                .map { it.element.bounds.centerY }
                .filter { it > fare.element.bounds.centerY + ORDER_EPSILON }
                .minOrNull()
            val distances = distanceCandidates.filter {
                it.element.bounds.centerY > fare.element.bounds.centerY + ORDER_EPSILON &&
                    (nextFareY == null || it.element.bounds.centerY < nextFareY)
            }
            OfferGroup(fare, distances)
        }

        val coherent = groups.filter { it.distances.isNotEmpty() }
        if (coherent.size > 1) {
            return OfferRecognition.NeedsReview(coherent.maxBy { it.score }.values(), "ambiguous_offer_groups")
        }

        val selected = coherent.singleOrNull()
            ?: groups.maxByOrNull { it.score }
            ?: return OfferRecognition.NotFound("offer_not_found")
        val suggestion = selected.valuesOrNull()

        if (selected.distances.isEmpty()) {
            return OfferRecognition.NeedsReview(suggestion, "distance_rows_missing")
        }
        if (selected.fare.structuralFallback && selected.distances.size < 2) {
            return OfferRecognition.NeedsReview(suggestion, "markerless_single_distance")
        }
        if (!selected.fare.token.markerCertain && !selected.fare.structuralFallback) {
            return OfferRecognition.NeedsReview(suggestion, "uncertain_currency_marker")
        }

        val confidence = minOf(
            selected.fare.element.confidence,
            selected.distances.minOf { it.element.confidence },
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
        val score: Float = fare.score + distances.sumOf { it.element.confidence.toDouble() }.toFloat()

        fun valuesOrNull(): OfferValues? = distances.takeIf { it.isNotEmpty() }?.let {
            when (it.size) {
                1 -> OfferValues(fare.token.value, null, null, it[0].value)
                2 -> OfferValues(fare.token.value, it[0].value, it[1].value, null)
                else -> OfferValues(fare.token.value, null, null, it.sumOf { distance -> distance.value })
            }
        }

        fun values(): OfferValues = requireNotNull(valuesOrNull())
    }

    private companion object {
        const val ORDER_EPSILON = .001f
        const val FARE_TO_DISTANCE_HEIGHT_RATIO = 1.15f
        const val MIN_CONFIDENCE = .50f
    }
}

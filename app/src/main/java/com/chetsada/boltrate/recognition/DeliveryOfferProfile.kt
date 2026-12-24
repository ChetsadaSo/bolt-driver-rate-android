package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal

class DeliveryOfferProfile : OfferProfile {
    override fun recognize(elements: List<OcrElement>): OfferRecognition {
        val fares = elements.flatMap { element ->
            NumericNormalizer.findCurrencyTokens(element.text)
                .filterNot { it.promotional }
                .map { FareCandidate(element, it) }
        }.filter { it.token.value > BigDecimal.ZERO }

        if (fares.isEmpty()) return OfferRecognition.NotFound("delivery_fare_not_found")

        val distances = elements.mapNotNull { element ->
            NumericNormalizer.parseDeliveryDistance(element.text)
                ?.takeIf { it > BigDecimal.ZERO }
                ?.let { DistanceCandidate(element, it) }
        }.sortedBy { it.element.bounds.centerY }

        val groups = fares.map { fare ->
            val before = distances.filter {
                it.element.bounds.centerY < fare.element.bounds.centerY - ORDER_EPSILON
            }
            val after = distances.filter {
                it.element.bounds.centerY > fare.element.bounds.centerY + ORDER_EPSILON
            }
            DeliveryGroup(fare, before, after)
        }
        val coherent = groups.filter { it.beforeFare.isNotEmpty() && it.afterFare.isEmpty() }

        if (coherent.isEmpty()) return OfferRecognition.NotFound("delivery_layout_not_found")
        if (coherent.size > 1) {
            return OfferRecognition.NeedsReview(coherent.maxBy { it.score }.values(), "ambiguous_delivery_fare")
        }

        val selected = coherent.single()
        val suggestion = selected.values()
        if (!selected.fare.token.markerCertain) {
            return OfferRecognition.NeedsReview(suggestion, "uncertain_delivery_currency")
        }

        val confidence = minOf(
            selected.fare.element.confidence,
            selected.beforeFare.minOf { it.element.confidence },
        )
        if (confidence < MIN_CONFIDENCE) {
            return OfferRecognition.NeedsReview(suggestion, "low_delivery_ocr_confidence")
        }

        return OfferRecognition.Recognized(suggestion, confidence)
    }

    private data class FareCandidate(
        val element: OcrElement,
        val token: CurrencyToken,
    )

    private data class DistanceCandidate(
        val element: OcrElement,
        val value: BigDecimal,
    )

    private data class DeliveryGroup(
        val fare: FareCandidate,
        val beforeFare: List<DistanceCandidate>,
        val afterFare: List<DistanceCandidate>,
    ) {
        val score: Float = fare.element.confidence +
            beforeFare.sumOf { it.element.confidence.toDouble() }.toFloat()

        fun values(): OfferValues = OfferValues(
            fare = fare.token.value,
            pickupKm = null,
            tripKm = null,
            explicitTotalKm = beforeFare.sumOf { it.value },
        )
    }

    private companion object {
        const val ORDER_EPSILON = .001f
        const val MIN_CONFIDENCE = .40f
    }
}

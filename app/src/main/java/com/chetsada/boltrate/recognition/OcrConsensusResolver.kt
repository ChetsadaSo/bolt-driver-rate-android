package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateCalculator
import java.math.BigDecimal

class OcrConsensusResolver {
    fun resolve(
        primary: AnalysisResult,
        secondary: AnalysisResult,
        primaryElements: List<OcrElement>,
        secondaryElements: List<OcrElement> = emptyList(),
    ): AnalysisResult {
        if (primary is AnalysisResult.Success && secondary is AnalysisResult.Review) {
            val suggestion = secondary.suggestion ?: return primary
            mergeValues(primary.values, suggestion, primaryElements, secondaryElements)?.let { merged ->
                if (merged.numericallyEquals(primary.values)) return primary
                val rate = RateCalculator.calculate(merged).getOrElse {
                    return AnalysisResult.Review(primary.values, ENGINES_DISAGREE)
                }
                return AnalysisResult.Success(merged, rate, SECONDARY_REVIEW_CONFIDENCE)
            }
            if (!primary.values.sameNonTripValues(suggestion)) {
                return AnalysisResult.Review(primary.values, ENGINES_DISAGREE)
            }
            return chooseByMapEvidence(primary, suggestion, SECONDARY_REVIEW_CONFIDENCE, primaryElements)
        }

        if (primary is AnalysisResult.Review && secondary is AnalysisResult.Success) {
            val suggestion = primary.suggestion ?: return secondary
            mergeValues(secondary.values, suggestion, secondaryElements, primaryElements)?.let { merged ->
                if (merged.numericallyEquals(secondary.values)) return secondary
                val rate = RateCalculator.calculate(merged).getOrElse {
                    return AnalysisResult.Review(secondary.values, ENGINES_DISAGREE)
                }
                return AnalysisResult.Success(merged, rate, SECONDARY_REVIEW_CONFIDENCE)
            }
            if (!secondary.values.sameNonTripValues(suggestion)) {
                return AnalysisResult.Review(secondary.values, ENGINES_DISAGREE)
            }
            return chooseByMapEvidence(
                secondary,
                suggestion,
                SECONDARY_REVIEW_CONFIDENCE,
                secondaryElements,
            )
        }

        if (primary is AnalysisResult.Review && secondary is AnalysisResult.Review) {
            val primaryValues = primary.suggestion
            val secondaryValues = secondary.suggestion
            if (primaryValues != null && secondaryValues != null) {
                mergeValues(primaryValues, secondaryValues, primaryElements, secondaryElements)?.let { merged ->
                    val rate = RateCalculator.calculate(merged).getOrElse { return primary }
                    return AnalysisResult.Success(merged, rate, DUAL_REVIEW_CONFIDENCE)
                }
            }
        }

        if (primary !is AnalysisResult.Success || secondary !is AnalysisResult.Success) {
            return when {
                primary is AnalysisResult.Success -> primary
                secondary is AnalysisResult.Success -> secondary
                primary is AnalysisResult.Review -> primary
                secondary is AnalysisResult.Review -> secondary
                else -> primary
            }
        }

        if (primary.values.fare.numericallyEquals(secondary.values.fare)) {
            val primaryRows = distanceRowCount(primary.values, primaryElements)
            val secondaryRows = distanceRowCount(secondary.values, secondaryElements)
            if (maxOf(primaryRows, secondaryRows) >= MIN_BUNDLED_DISTANCE_ROWS && primaryRows != secondaryRows) {
                return if (primaryRows > secondaryRows) primary else secondary
            }
        }

        mergeValues(primary.values, secondary.values, primaryElements, secondaryElements)?.let { merged ->
            if (merged.numericallyEquals(primary.values)) return primary
            if (merged.numericallyEquals(secondary.values)) return secondary
            val rate = RateCalculator.calculate(merged).getOrElse {
                return AnalysisResult.Review(primary.values, ENGINES_DISAGREE)
            }
            return AnalysisResult.Success(merged, rate, minOf(primary.confidence, secondary.confidence))
        }
        if (!primary.values.sameNonTripValues(secondary.values)) {
            return AnalysisResult.Review(primary.values, ENGINES_DISAGREE)
        }

        return chooseByMapEvidence(primary, secondary.values, secondary.confidence, primaryElements)
    }

    private fun distanceRowCount(values: OfferValues, elements: List<OcrElement>): Int {
        val fareY = elements.asSequence()
            .filter { element ->
                val markedFare = NumericNormalizer.findCurrencyTokens(element.text)
                    .any { !it.promotional && it.value.numericallyEquals(values.fare) }
                val markerlessFare = NumericNormalizer.findStandaloneDecimalTokens(element.text)
                    .any { it.value.numericallyEquals(values.fare) }
                markedFare || markerlessFare
            }
            .map { it.bounds.centerY }
            .minOrNull()

        if (fareY != null) {
            return elements.count {
                it.bounds.centerY > fareY + ORDER_EPSILON &&
                    NumericNormalizer.parseDistance(it.text) != null
            }
        }

        return when {
            values.explicitTotalKm != null -> 1
            else -> listOfNotNull(values.pickupKm, values.tripKm).size
        }
    }

    private fun chooseByMapEvidence(
        primary: AnalysisResult.Success,
        secondaryValues: OfferValues,
        secondaryConfidence: Float,
        primaryElements: List<OcrElement>,
    ): AnalysisResult {
        val mapDistances = primaryElements.asSequence()
            .filter { it.bounds.centerY < MAP_REGION_BOTTOM }
            .mapNotNull { NumericNormalizer.parseDistance(it.text) }
            .toList()
        val primaryMatchesMap = mapDistances.any { it.numericallyEquals(primary.values.tripKm) }
        val secondaryMatchesMap = mapDistances.any { it.numericallyEquals(secondaryValues.tripKm) }

        return when {
            primaryMatchesMap && !secondaryMatchesMap -> primary
            secondaryMatchesMap && !primaryMatchesMap -> {
                val rate = RateCalculator.calculate(secondaryValues).getOrElse {
                    return AnalysisResult.Review(primary.values, ENGINES_DISAGREE)
                }
                AnalysisResult.Success(secondaryValues, rate, secondaryConfidence)
            }
            else -> AnalysisResult.Review(primary.values, ENGINES_DISAGREE)
        }
    }

    private fun OfferValues.numericallyEquals(other: OfferValues): Boolean =
        fare.numericallyEquals(other.fare) &&
            pickupKm.numericallyEquals(other.pickupKm) &&
            tripKm.numericallyEquals(other.tripKm) &&
            explicitTotalKm.numericallyEquals(other.explicitTotalKm)

    private fun OfferValues.sameNonTripValues(other: OfferValues): Boolean =
        fare.numericallyEquals(other.fare) &&
            pickupKm.numericallyEquals(other.pickupKm) &&
            explicitTotalKm.numericallyEquals(other.explicitTotalKm)

    private fun mergeValues(
        primary: OfferValues,
        secondary: OfferValues,
        primaryElements: List<OcrElement>,
        secondaryElements: List<OcrElement>,
    ): OfferValues? {
        val fare = resolveFare(primary.fare, secondary.fare, primaryElements, secondaryElements)
            ?: return null
        if (primary.explicitTotalKm != null || secondary.explicitTotalKm != null) {
            if (primary.pickupKm != null || primary.tripKm != null) return null
            if (secondary.pickupKm != null || secondary.tripKm != null) return null
            val total = resolveDistance(
                primary.explicitTotalKm,
                secondary.explicitTotalKm,
                primaryElements,
                secondaryElements,
            ) ?: return null
            return OfferValues(fare, null, null, total)
        }
        val pickup = resolveDistance(primary.pickupKm, secondary.pickupKm, primaryElements, secondaryElements)
            ?: return null
        val trip = resolveDistance(primary.tripKm, secondary.tripKm, primaryElements, secondaryElements)
            ?: return null
        if (!primary.explicitTotalKm.numericallyEquals(secondary.explicitTotalKm)) return null
        return OfferValues(fare, pickup, trip, primary.explicitTotalKm)
    }

    private fun resolveFare(
        primary: BigDecimal,
        secondary: BigDecimal,
        primaryElements: List<OcrElement>,
        secondaryElements: List<OcrElement>,
    ): BigDecimal? {
        if (primary.numericallyEquals(secondary)) return primary

        val primaryDigits = primary.toPlainString().replace(".", "")
        val secondaryDigits = secondary.toPlainString().replace(".", "")
        return when {
            primaryDigits.length > secondaryDigits.length &&
                primaryDigits.endsWith(secondaryDigits) &&
                fareIsVisible(primary, primaryElements) -> primary
            secondaryDigits.length > primaryDigits.length &&
                secondaryDigits.endsWith(primaryDigits) &&
                fareIsVisible(secondary, secondaryElements) -> secondary
            else -> null
        }
    }

    private fun fareIsVisible(candidate: BigDecimal, elements: List<OcrElement>): Boolean =
        elements.any { element ->
            element.confidence >= MIN_FARE_EVIDENCE_CONFIDENCE &&
                (
                    NumericNormalizer.findCurrencyTokens(element.text)
                        .any { !it.promotional && it.value.numericallyEquals(candidate) } ||
                        NumericNormalizer.findStandaloneDecimalTokens(element.text)
                            .any { it.value.numericallyEquals(candidate) }
                    )
        }

    private fun resolveDistance(
        primary: BigDecimal?,
        secondary: BigDecimal?,
        primaryElements: List<OcrElement>,
        secondaryElements: List<OcrElement>,
    ): BigDecimal? {
        if (primary == null || secondary == null) return primary.takeIf { secondary == null }
        if (primary.numericallyEquals(secondary)) return primary
        val primaryHasDecimalEvidence = decimalIsVisible(primary, secondary, primaryElements)
        val secondaryHasDecimalEvidence = decimalIsVisible(secondary, primary, secondaryElements)
        return when {
            primaryHasDecimalEvidence && !secondaryHasDecimalEvidence -> primary
            secondaryHasDecimalEvidence && !primaryHasDecimalEvidence -> secondary
            else -> null
        }
    }

    private fun decimalIsVisible(
        candidate: BigDecimal,
        compactAlternative: BigDecimal,
        elements: List<OcrElement>,
    ): Boolean {
        if (candidate.scale() <= 0 || compactAlternative.scale() > 0) return false
        if (compactAlternative.toPlainString() != candidate.toPlainString().replace(".", "")) return false
        return elements.any { element ->
            element.confidence >= MIN_DECIMAL_EVIDENCE_CONFIDENCE &&
                (element.text.contains('.') || element.text.contains(':')) &&
                NumericNormalizer.parseDistance(element.text).numericallyEquals(candidate)
        }
    }

    private fun BigDecimal?.numericallyEquals(other: BigDecimal?): Boolean = when {
        this == null || other == null -> this == null && other == null
        else -> compareTo(other) == 0
    }

    private companion object {
        const val MAP_REGION_BOTTOM = .55f
        const val ENGINES_DISAGREE = "ocr_engines_disagree"
        const val SECONDARY_REVIEW_CONFIDENCE = .50f
        const val DUAL_REVIEW_CONFIDENCE = .50f
        const val MIN_DECIMAL_EVIDENCE_CONFIDENCE = .55f
        const val MIN_FARE_EVIDENCE_CONFIDENCE = .55f
        const val MIN_BUNDLED_DISTANCE_ROWS = 3
        const val ORDER_EPSILON = .001f
    }
}

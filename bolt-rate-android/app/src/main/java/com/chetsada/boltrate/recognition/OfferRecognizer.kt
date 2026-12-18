package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateCalculator
import com.chetsada.boltrate.domain.RateResult

sealed interface AnalysisResult {
    data class Success(
        val values: OfferValues,
        val rate: RateResult,
        val confidence: Float,
    ) : AnalysisResult

    data class Review(
        val suggestion: OfferValues?,
        val reason: String,
    ) : AnalysisResult

    data class Failure(val reason: String) : AnalysisResult
}

class OfferRecognizer(private val profiles: List<OfferProfile>) {
    fun analyze(elements: List<OcrElement>): AnalysisResult {
        val profileResults = profiles.map { it.recognize(elements) }
        val recognized = profileResults.filterIsInstance<OfferRecognition.Recognized>()
            .sortedByDescending { it.confidence }

        if (recognized.size > 1 && recognized[0].confidence - recognized[1].confidence < PROFILE_MARGIN) {
            return AnalysisResult.Review(recognized[0].values, "ambiguous_profile")
        }

        recognized.firstOrNull()?.let { match ->
            val rate = RateCalculator.calculate(match.values).getOrElse {
                return AnalysisResult.Failure("invalid_values")
            }
            return AnalysisResult.Success(match.values, rate, match.confidence)
        }

        profileResults.filterIsInstance<OfferRecognition.NeedsReview>().firstOrNull()?.let {
            return AnalysisResult.Review(it.suggestion, it.reason)
        }

        val failure = profileResults.filterIsInstance<OfferRecognition.NotFound>().firstOrNull()
        return AnalysisResult.Failure(failure?.reason ?: "offer_not_found")
    }

    private companion object {
        const val PROFILE_MARGIN = .05f
    }
}

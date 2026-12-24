package com.chetsada.boltrate.recognition

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferRecognizerTest {
    private val recognizer = OfferRecognizer(listOf(BoltOfferProfile()))

    @Test
    fun `calculates confident Bolt recognition`() {
        val result = recognizer.analyze(
            listOf(
                e("฿872.45", .07f, .57f, .51f, .64f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is AnalysisResult.Success)
        result as AnalysisResult.Success
        assertEquals(BigDecimal("74.3"), result.rate.totalKm)
        assertEquals(BigDecimal("11.74"), result.rate.bahtPerKm)
    }

    @Test
    fun `returns review for ambiguous Bolt recognition`() {
        val result = recognizer.analyze(
            listOf(
                e("฿872.45", .07f, .58f, .38f, .64f),
                e("฿862.45", .50f, .58f, .81f, .64f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is AnalysisResult.Review)
    }

    @Test
    fun `returns failure when required fields are absent`() {
        val result = recognizer.analyze(listOf(e("ข้อความทั่วไป", .1f, .6f, .5f, .7f)))

        assertEquals(AnalysisResult.Failure("fare_not_found"), result)
    }

    @Test
    fun `propagates calculator failure for zero total distance`() {
        val result = recognizer.analyze(
            listOf(
                e("฿100.00", .07f, .57f, .51f, .64f),
                e("1 นาที • 0 km", .11f, .72f, .44f, .76f),
                e("1 นาที • 0 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertEquals(AnalysisResult.Failure("invalid_values"), result)
    }

    private fun e(
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) = OcrElement(text, NormalizedRect(left, top, right, bottom), .98f)
}

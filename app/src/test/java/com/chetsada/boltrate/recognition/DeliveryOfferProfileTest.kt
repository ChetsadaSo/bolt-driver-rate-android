package com.chetsada.boltrate.recognition

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryOfferProfileTest {
    private val profile = DeliveryOfferProfile()

    @Test
    fun `recognizes pickup and trip distance before fare from real Android OCR`() {
        val result = profile.recognize(
            listOf(
                e("-39.4 n, NnAa", .145f, .161f, .458f),
                e("307.6 nu.", .218f, .230f, .706f),
                e("B1,700.00", .454f, .475f, .832f),
            ),
        )

        assertTrue("Expected Recognized but was $result", result is OfferRecognition.Recognized)
        val values = (result as OfferRecognition.Recognized).values
        assertEquals(BigDecimal("1700.00"), values.fare)
        assertEquals(BigDecimal("347.0"), values.explicitTotalKm)
    }

    @Test
    fun `recognizes low resolution gallery OCR from the driver device`() {
        val result = profile.recognize(
            listOf(
                e("~39.4 nA. NnA", .135f, .150f, .447f),
                e("307.6 nA.", .211f, .221f, .748f),
                e("B1,700.00", .452f, .474f, .845f),
            ),
        )

        assertTrue("Expected Recognized but was $result", result is OfferRecognition.Recognized)
        val values = (result as OfferRecognition.Recognized).values
        assertEquals(BigDecimal("1700.00"), values.fare)
        assertEquals(BigDecimal("347.0"), values.explicitTotalKm)
    }

    @Test
    fun `uses one delivery distance when the screen has no pickup distance`() {
        val result = profile.recognize(
            listOf(
                e("307.6 กม.", .218f, .230f, .75f),
                e("฿1,700.00", .454f, .475f, .85f),
            ),
        )

        assertTrue("Expected Recognized but was $result", result is OfferRecognition.Recognized)
        assertEquals(
            BigDecimal("307.6"),
            (result as OfferRecognition.Recognized).values.explicitTotalKm,
        )
    }

    @Test
    fun `does not compete with Bolt when kilometre rows follow the fare`() {
        val result = profile.recognize(
            listOf(
                e("109.1 km · 130 นาที", .40f, .44f, .80f),
                e("฿805.13", .55f, .60f, .80f),
                e("2 นาที · 2.1 km", .70f, .74f, .80f),
                e("130 นาที · 109.1 km", .80f, .84f, .80f),
            ),
        )

        assertTrue(result is OfferRecognition.NotFound)
    }

    private fun e(text: String, top: Float, bottom: Float, confidence: Float): OcrElement =
        OcrElement(
            text = text,
            bounds = NormalizedRect(.05f, top, .80f, bottom),
            confidence = confidence,
        )
}

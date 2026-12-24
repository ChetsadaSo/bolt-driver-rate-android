package com.chetsada.boltrate.recognition

import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateCalculator
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrConsensusResolverTest {
    private val resolver = OcrConsensusResolver()

    @Test
    fun `uses decimal distance when the second OCR and map duplicate agree`() {
        val primary = success("805.13", "2.1", "1091", .80f)
        val secondary = success("805.13", "2.1", "109.1", .72f)
        val elements = listOf(e("109.1 km · 130 นาที", .45f))

        val result = resolver.resolve(primary, secondary, elements)

        assertEquals(BigDecimal("109.1"), (result as AnalysisResult.Success).values.tripKm)
        assertEquals(BigDecimal("7.24"), result.rate.bahtPerKm)
    }

    @Test
    fun `uses reviewed secondary values when their trip distance matches the map`() {
        val primary = success("805.13", "1.7", "1091", .80f)
        val secondaryValues = values("805.13", "1.7", "109.1")
        val secondary = AnalysisResult.Review(secondaryValues, "low_ocr_confidence")
        val elements = listOf(e("109.1 km · 130 นาที", .45f))

        val result = resolver.resolve(primary, secondary, elements)

        assertEquals(BigDecimal("109.1"), (result as AnalysisResult.Success).values.tripKm)
        assertEquals(BigDecimal("7.27"), result.rate.bahtPerKm)
    }

    @Test
    fun `uses a decimal explicitly seen by the second OCR when compact digits match`() {
        val primary = success("805.13", "1.7", "1091", .80f)
        val secondaryValues = values("805.13", "1.7", "109.1")
        val secondary = AnalysisResult.Review(secondaryValues, "low_ocr_confidence")
        val secondaryElements = listOf(e("130 min · 109.1 km", .78f, .70f))

        val result = resolver.resolve(primary, secondary, emptyList(), secondaryElements)

        assertEquals(BigDecimal("109.1"), (result as AnalysisResult.Success).values.tripKm)
    }

    @Test
    fun `combines independently confirmed decimal pickup and trip values`() {
        val primary = success("805.13", "2.1", "1091", .80f)
        val secondaryValues = values("805.13", "21", "109.1")
        val secondary = AnalysisResult.Review(secondaryValues, "low_ocr_confidence")
        val primaryElements = listOf(e("2 min · 2.1 km", .71f, .70f))
        val secondaryElements = listOf(e("130 min · 109.1 km", .78f, .70f))

        val result = resolver.resolve(primary, secondary, primaryElements, secondaryElements)

        val values = (result as AnalysisResult.Success).values
        assertEquals(BigDecimal("2.1"), values.pickupKm)
        assertEquals(BigDecimal("109.1"), values.tripKm)
        assertEquals(BigDecimal("7.24"), result.rate.bahtPerKm)
    }

    @Test
    fun `does not insert a decimal from weak secondary evidence`() {
        val primary = success("805.13", "1.7", "1091", .80f)
        val secondaryValues = values("805.13", "1.7", "109.1")
        val secondary = AnalysisResult.Review(secondaryValues, "low_ocr_confidence")
        val secondaryElements = listOf(e("130 min · 109.1 km", .78f, .30f))

        val result = resolver.resolve(primary, secondary, emptyList(), secondaryElements)

        assertTrue(result is AnalysisResult.Review)
    }

    @Test
    fun `keeps a real thousand kilometre distance when it matches the map`() {
        val primary = success("805.13", "2.1", "1091", .80f)
        val secondary = success("805.13", "2.1", "109.1", .72f)
        val elements = listOf(e("1091 km · 900 นาที", .45f))

        val result = resolver.resolve(primary, secondary, elements)

        assertEquals(BigDecimal("1091"), (result as AnalysisResult.Success).values.tripKm)
    }

    @Test
    fun `requires review when OCR engines disagree without map evidence`() {
        val primary = success("805.13", "2.1", "1091", .80f)
        val secondary = success("805.13", "2.1", "109.1", .72f)

        val result = resolver.resolve(primary, secondary, emptyList())

        assertTrue(result is AnalysisResult.Review)
        assertEquals("ocr_engines_disagree", (result as AnalysisResult.Review).reason)
    }

    @Test
    fun `returns the primary result when both OCR engines agree`() {
        val primary = success("490.21", "10.7", "38.3", .80f)
        val secondary = success("490.21", "10.7", "38.3", .72f)

        val result = resolver.resolve(primary, secondary, emptyList())

        assertEquals(primary, result)
    }

    private fun success(fare: String, pickup: String, trip: String, confidence: Float): AnalysisResult.Success {
        val values = values(fare, pickup, trip)
        return AnalysisResult.Success(values, RateCalculator.calculate(values).getOrThrow(), confidence)
    }

    private fun values(fare: String, pickup: String, trip: String): OfferValues =
        OfferValues(fare.bd(), pickup.bd(), trip.bd(), null)

    private fun e(text: String, top: Float, confidence: Float = .9f): OcrElement = OcrElement(
        text = text,
        bounds = NormalizedRect(.20f, top, .70f, top + .04f),
        confidence = confidence,
    )

    private fun String.bd(): BigDecimal = BigDecimal(this)
}

package com.chetsada.boltrate.recognition

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoltOfferProfileTest {
    private val profile = BoltOfferProfile()

    @Test
    fun `recognizes values from real Android OCR when baht decimal and distance dot are dropped`() {
        val result = profile.recognize(
            listOf(
                e("B80513 (pangnß)", .072f, .611f, .528f, .647f, confidence = .625f),
                e("2 unñ • 2.1 km", .152f, .717f, .445f, .742f, confidence = .552f),
                e("130 wnñ •109:1 km", .139f, .778f, .547f, .804f, confidence = .606f),
            ),
        ).recognized()

        assertEquals("805.13".bd(), result.values.fare)
        assertEquals("2.1".bd(), result.values.pickupKm)
        assertEquals("109.1".bd(), result.values.tripKm)
    }

    @Test
    fun `preserves a four digit distance because long Bolt trips are valid`() {
        val result = profile.recognize(
            listOf(
                e("B80513 (pangnß)", .072f, .611f, .528f, .647f, confidence = .625f),
                e("2 unñ • 2.1 km", .152f, .717f, .445f, .742f, confidence = .552f),
                e("130 unñ • 1091 km", .139f, .778f, .547f, .804f, confidence = .606f),
            ),
        ).recognized()

        assertEquals("805.13".bd(), result.values.fare)
        assertEquals("2.1".bd(), result.values.pickupKm)
        assertEquals("1091".bd(), result.values.tripKm)
    }

    @Test
    fun `recognizes XL offer when Android OCR joins the baht marker to a decimal fare`() {
        val result = profile.recognize(
            listOf(
                e("B490.21 (uanqnâ)", .067f, .569f, .484f, .604f, confidence = .578f),
                e("28 unñ 10.7 km", .136f, .690f, .465f, .713f, confidence = .715f),
                e("o 72 unñ 38.3 km", .093f, .769f, .475f, .792f, confidence = .694f),
            ),
        ).recognized()

        assertEquals("490.21".bd(), result.values.fare)
        assertEquals("10.7".bd(), result.values.pickupKm)
        assertEquals("38.3".bd(), result.values.tripKm)
    }

    @Test
    fun `recognizes offer from full screen structure when OCR drops the baht marker and Thai label`() {
        val result = profile.recognize(
            listOf(
                e("38.3 km 72 unñ", .22f, .45f, .58f, .48f),
                e("490.21 (uanqnâ)", .067f, .569f, .484f, .604f, confidence = .578f),
                e("28 unñ 10.7 km", .136f, .690f, .465f, .713f, confidence = .715f),
                e("o 72 unñ 38.3 km", .093f, .769f, .475f, .792f, confidence = .694f),
            ),
        ).recognized()

        assertEquals("490.21".bd(), result.values.fare)
        assertEquals("10.7".bd(), result.values.pickupKm)
        assertEquals("38.3".bd(), result.values.tripKm)
    }

    @Test
    fun `does not use a markerless decimal when it is not followed by exactly two card distances`() {
        val result = profile.recognize(
            listOf(
                e("490.21", .067f, .569f, .484f, .604f),
                e("28 unñ 10.7 km", .136f, .690f, .465f, .713f),
            ),
        )

        assertTrue(result !is OfferRecognition.Recognized)
    }

    @Test
    fun `does not treat a markerless bonus on the right as the net fare`() {
        val result = profile.recognize(
            listOf(
                e("322.64", .55f, .51f, .86f, .54f),
                e("2 unñ 1.3 km", .11f, .72f, .44f, .76f),
                e("92 unñ 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result !is OfferRecognition.Recognized)
    }

    @Test
    fun `recognizes Basic offer and ignores map duplicate`() {
        val result = profile.recognize(
            listOf(
                e("264.1 km · 220 นาที", .30f, .44f, .66f, .48f),
                e("฿1,520.20 (ยอดสุทธิ)", .08f, .58f, .52f, .64f),
                e("2 นาที • 0.5 km", .11f, .72f, .45f, .76f),
                e("220 นาที • 264.1 km", .11f, .81f, .55f, .85f),
            ),
        ).recognized()

        assertEquals("1520.20".bd(), result.values.fare)
        assertEquals("0.5".bd(), result.values.pickupKm)
        assertEquals("264.1".bd(), result.values.tripKm)
    }

    @Test
    fun `recognizes Wait and Save dark offer`() {
        val result = profile.recognize(
            listOf(
                e("135.2 km · 153 นาที", .55f, .36f, .94f, .40f),
                e("฿953.63 (ยอดสุทธิ)", .07f, .60f, .46f, .66f),
                e("13 นาที • 5.4 km", .10f, .73f, .47f, .77f),
                e("153 นาที • 135.2 km", .10f, .82f, .56f, .86f),
            ),
        ).recognized()

        assertEquals("953.63".bd(), result.values.fare)
        assertEquals("5.4".bd(), result.values.pickupKm)
        assertEquals("135.2".bd(), result.values.tripKm)
    }

    @Test
    fun `recognizes a tall letterboxed priority card positioned high on screen`() {
        val result = profile.recognize(
            listOf(
                e("รวม +฿384.17", .14f, .30f, .52f, .35f),
                e("฿4,251.36 (ยอดสุทธิ)", .08f, .37f, .66f, .42f),
                e("7 นาที • 5.1 km", .11f, .56f, .51f, .60f),
                e("500 นาที • 624 km", .11f, .68f, .57f, .72f),
            ),
        ).recognized()

        assertEquals("4251.36".bd(), result.values.fare)
        assertEquals("5.1".bd(), result.values.pickupKm)
        assertEquals("624".bd(), result.values.tripKm)
    }

    @Test
    fun `recognizes offer content regardless of absolute screen position`() {
        val result = profile.recognize(
            listOf(
                e("฿600.00 (ยอดสุทธิ)", .08f, .05f, .55f, .10f),
                e("8 นาที • 4 km", .11f, .24f, .45f, .28f),
                e("90 นาที • 96 km", .11f, .42f, .49f, .46f),
            ),
        ).recognized()

        assertEquals("600.00".bd(), result.values.fare)
        assertEquals("4".bd(), result.values.pickupKm)
        assertEquals("96".bd(), result.values.tripKm)
    }

    @Test
    fun `uses one distance after the fare as the explicit total`() {
        val result = profile.recognize(
            listOf(
                e("120 km", .20f, .10f, .40f, .14f),
                e("฿900.00 ยอดสุทธิ", .08f, .40f, .55f, .46f),
                e("รวมระยะทาง 150 km", .11f, .60f, .52f, .64f),
            ),
        ).recognized()

        assertEquals("150".bd(), result.values.explicitTotalKm)
        assertEquals(null, result.values.pickupKm)
        assertEquals(null, result.values.tripKm)
    }

    @Test
    fun `sums every distance after the fare for a bundled job`() {
        val result = profile.recognize(
            listOf(
                e("฿1,200.00 ยอดสุทธิ", .08f, .30f, .60f, .36f),
                e("ไปรับ 5 km", .11f, .45f, .42f, .49f),
                e("ส่งจุดแรก 40.5 km", .11f, .58f, .55f, .62f),
                e("ส่งจุดสอง 12 km", .11f, .72f, .52f, .76f),
            ),
        ).recognized()

        assertEquals("57.5".bd(), result.values.explicitTotalKm)
    }

    @Test
    fun `chooses dominant net fare instead of promotional bonus`() {
        val result = profile.recognize(
            listOf(
                e("รวม +฿322.64", .55f, .51f, .86f, .54f),
                e("฿872.45 (ยอดสุทธิ)", .07f, .57f, .51f, .64f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
                e("73 km · 92 นาที", .27f, .43f, .62f, .47f),
            ),
        ).recognized()

        assertEquals("872.45".bd(), result.values.fare)
        assertEquals("1.3".bd(), result.values.pickupKm)
        assertEquals("73".bd(), result.values.tripKm)
    }

    @Test
    fun `returns review when two fare candidates are similarly plausible`() {
        val result = profile.recognize(
            listOf(
                e("฿872.45", .07f, .58f, .38f, .64f),
                e("฿862.45", .50f, .58f, .81f, .64f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is OfferRecognition.NeedsReview)
    }

    @Test
    fun `returns not found when fare is missing`() {
        val result = profile.recognize(
            listOf(
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is OfferRecognition.NotFound)
    }

    @Test
    fun `does not claim support for Thai-only numbers`() {
        val result = profile.recognize(
            listOf(
                e("฿๘๗๒.๔๕", .07f, .58f, .38f, .64f),
                e("๒ นาที • ๑.๓ km", .11f, .72f, .44f, .76f),
                e("๙๒ นาที • ๗๓ km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is OfferRecognition.NotFound)
    }

    @Test
    fun `does not recognize promotional currency as the only fare`() {
        val result = profile.recognize(
            listOf(
                e("รวม +฿322.64", .55f, .57f, .86f, .63f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is OfferRecognition.NeedsReview)
    }

    @Test
    fun `uses non promotional fare when OCR merges bonus and fare on one line`() {
        val result = profile.recognize(
            listOf(
                e("รวม +฿322.64 ฿872.45", .07f, .57f, .86f, .64f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        ).recognized()

        assertEquals("872.45".bd(), result.values.fare)
    }

    @Test
    fun `requires review for uncertain OCR currency marker`() {
        val result = profile.recognize(
            listOf(
                e("B 872.45", .07f, .57f, .51f, .64f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f),
            ),
        )

        assertTrue(result is OfferRecognition.NeedsReview)
    }

    @Test
    fun `requires review when two complete offer groups are plausible`() {
        val result = profile.recognize(
            listOf(
                e("฿500.00", .07f, .46f, .34f, .52f),
                e("2 นาที • 1 km", .11f, .55f, .40f, .59f),
                e("30 นาที • 20 km", .11f, .62f, .45f, .66f),
                e("฿872.45 ยอดสุทธิ", .07f, .68f, .62f, .74f),
                e("2 นาที • 1.3 km", .11f, .77f, .44f, .81f),
                e("92 นาที • 73 km", .11f, .86f, .49f, .90f),
            ),
        )

        assertTrue(result is OfferRecognition.NeedsReview)
    }

    @Test
    fun `recognizes complete valid values even when OCR confidence is low`() {
        val result = profile.recognize(
            listOf(
                e("฿872.45", .07f, .57f, .51f, .64f, confidence = .2f),
                e("2 นาที • 1.3 km", .11f, .72f, .44f, .76f, confidence = .2f),
                e("92 นาที • 73 km", .11f, .81f, .49f, .85f, confidence = .2f),
            ),
        )

        val recognized = result.recognized()
        assertEquals("872.45".bd(), recognized.values.fare)
        assertEquals("1.3".bd(), recognized.values.pickupKm)
        assertEquals("73".bd(), recognized.values.tripKm)
    }

    private fun OfferRecognition.recognized(): OfferRecognition.Recognized {
        assertTrue("Expected Recognized but was $this", this is OfferRecognition.Recognized)
        return this as OfferRecognition.Recognized
    }

    private fun e(
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        confidence: Float = .98f,
    ): OcrElement = OcrElement(text, NormalizedRect(left, top, right, bottom), confidence)

    private fun String.bd(): BigDecimal = BigDecimal(this)
}

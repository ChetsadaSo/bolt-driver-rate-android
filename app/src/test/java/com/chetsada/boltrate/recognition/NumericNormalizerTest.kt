package com.chetsada.boltrate.recognition

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumericNormalizerTest {
    @Test
    fun `parses currency with symbol separators and OCR marker variants`() {
        val cases = mapOf(
            "฿1,520.20 (ยอดสุทธิ)" to "1520.20",
            "+฿322.64" to "322.64",
            "B 872.45" to "872.45",
            "8 953.63" to "953.63",
            "B4, 251. 36 (wanaus)" to "4251.36",
            "B4 251.36 (gamavs)" to "4251.36",
        )

        cases.forEach { (input, expected) ->
            assertEquals(BigDecimal(expected), NumericNormalizer.parseCurrency(input))
        }
    }

    @Test
    fun `parses integer and decimal kilometre values`() {
        val cases = mapOf(
            "2 นาที • 0.5 km" to "0.5",
            "220 นาที · 264.1 KM" to "264.1",
            "92 นาที • 73 km" to "73",
            "ระยะทาง 12.5 กม." to "12.5",
        )

        cases.forEach { (input, expected) ->
            assertEquals(BigDecimal(expected), NumericNormalizer.parseDistance(input))
        }
    }

    @Test
    fun `rejects unrelated malformed and Thai digit values`() {
        listOf(
            "45 หมู่ 2 บ้านกรด 13160",
            "ไม่มีระยะทาง",
            "km",
            "๑๒.๕ km",
            "฿",
        ).forEach { input ->
            assertNull(NumericNormalizer.parseDistance(input))
        }

        assertNull(NumericNormalizer.parseCurrency("ยอดสุทธิ"))
        assertNull(NumericNormalizer.parseCurrency("1520.20"))
        assertNull(NumericNormalizer.parseCurrency("872.45"))
    }

    @Test
    fun `preserves promotional and uncertain currency evidence`() {
        val tokens = NumericNormalizer.findCurrencyTokens("รวม +฿322.64 ฿872.45")

        assertEquals(2, tokens.size)
        assertEquals(BigDecimal("322.64"), tokens[0].value)
        assertEquals(true, tokens[0].promotional)
        assertEquals(true, tokens[0].markerCertain)
        assertEquals(BigDecimal("872.45"), tokens[1].value)
        assertEquals(false, tokens[1].promotional)
        assertEquals(true, tokens[1].markerCertain)

        val uncertain = NumericNormalizer.findCurrencyTokens("B 872.45").single()
        assertEquals(false, uncertain.markerCertain)
    }

    @Test
    fun `parses complete distance tokens without truncating malformed input`() {
        assertEquals(BigDecimal("1300"), NumericNormalizer.parseDistance("1,300 km"))
        assertEquals(BigDecimal("-1.3"), NumericNormalizer.parseDistance("-1.3 km"))
        assertNull(NumericNormalizer.parseDistance("1.2.3 km"))
    }

    @Test
    fun `parses Thai kilometre units as rendered by Latin OCR`() {
        assertEquals(BigDecimal("39.4"), NumericNormalizer.parseDeliveryDistance("-39.4 n, NnAa"))
        assertEquals(BigDecimal("307.6"), NumericNormalizer.parseDeliveryDistance("307.6 nu."))
        assertEquals(BigDecimal("39.4"), NumericNormalizer.parseDeliveryDistance("~39.4 nA. NnA"))
        assertEquals(BigDecimal("307.6"), NumericNormalizer.parseDeliveryDistance("307.6 nA."))
        assertEquals(BigDecimal("307.6"), NumericNormalizer.parseDeliveryDistance("307.6 กม."))
    }
}

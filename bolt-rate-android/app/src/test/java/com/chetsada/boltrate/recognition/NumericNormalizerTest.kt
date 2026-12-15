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
    }
}

package com.chetsada.boltrate.recognition

import java.math.BigDecimal

object NumericNormalizer {
    private val currencyPattern = Regex(
        pattern = """(?:\+\s*)?(?:฿|[B8])\s*([0-9][0-9, ]*(?:\.[0-9]+)?)""",
        option = RegexOption.IGNORE_CASE,
    )
    private val distancePattern = Regex(
        pattern = """([0-9]+(?:\.[0-9]+)?)\s*(?:k\s*m|กม\.?)""",
        option = RegexOption.IGNORE_CASE,
    )

    fun parseCurrency(text: String): BigDecimal? =
        currencyPattern.find(text)?.groupValues?.get(1)?.toDecimal()

    fun parseDistance(text: String): BigDecimal? =
        distancePattern.find(text)?.groupValues?.get(1)?.toDecimal()

    private fun String.toDecimal(): BigDecimal? =
        replace(",", "")
            .replace(" ", "")
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { BigDecimal(it) }.getOrNull() }
}

package com.chetsada.boltrate.recognition

import java.math.BigDecimal

data class CurrencyToken(
    val value: BigDecimal,
    val promotional: Boolean,
    val markerCertain: Boolean,
    val startIndex: Int,
)

object NumericNormalizer {
    private const val NUMBER = "(?:[1-9][0-9]{0,2}(?:,[0-9]{3})+|0|[1-9][0-9]*)(?:\\.[0-9]{1,2})?"
    private const val DECIMAL_NUMBER = "(?:[1-9][0-9]{0,2}(?:,[0-9]{3})+|0|[1-9][0-9]*)\\.[0-9]{1,2}"
    private const val DISTANCE_NUMBER = "(?:[1-9][0-9]{0,2}(?:,[0-9]{3})+|0|[1-9][0-9]*)(?:[.:][0-9]{1,2})?"
    private val currencySymbolPattern = Regex(
        pattern = "(?<![0-9A-Za-z.,])(\\+\\s*)?฿\\s*($NUMBER)(?![0-9.,])",
    )
    private val uncertainCurrencyPattern = Regex(
        pattern = "(?<![0-9A-Za-z.,])(\\+\\s*)?([B8])\\s+($NUMBER)(?![0-9.,])",
        option = RegexOption.IGNORE_CASE,
    )
    private val joinedOcrCurrencyPattern = Regex(
        pattern = "(?<![0-9A-Za-z.,])(\\+\\s*)?(B)($DECIMAL_NUMBER)(?![0-9.,])",
        option = RegexOption.IGNORE_CASE,
    )
    private val compactOcrCurrencyPattern = Regex(
        pattern = "(?<![0-9A-Za-z.,])(\\+\\s*)?(B)([0-9]{3,6})(?![0-9.,])",
        option = RegexOption.IGNORE_CASE,
    )
    private val distancePattern = Regex(
        pattern = "(?<![0-9.,])([+-]?$DISTANCE_NUMBER)\\s*(?:k\\s*m|กม\\.?)(?![A-Za-z0-9])",
        option = RegexOption.IGNORE_CASE,
    )
    private val deliveryDistancePattern = Regex(
        pattern = "(?<![0-9.,])([~≈+-]?$DISTANCE_NUMBER)\\s*(?:k\\s*m|กม\\.?|n\\s*[,ua]\\.?)(?![A-Za-z0-9])",
        option = RegexOption.IGNORE_CASE,
    )
    private val standaloneDecimalPattern = Regex(
        pattern = "(?<![0-9.,])($DECIMAL_NUMBER)(?![0-9.,])",
    )

    fun findCurrencyTokens(text: String): List<CurrencyToken> {
        val normalizedText = text.normalizeCurrencySpacing()
        val certain = currencySymbolPattern.findAll(normalizedText).mapNotNull { match ->
            match.groupValues[2].toDecimal()?.let { value ->
                CurrencyToken(value, match.groupValues[1].isNotBlank(), true, match.range.first)
            }
        }
        val uncertain = uncertainCurrencyPattern.findAll(normalizedText).mapNotNull { match ->
            match.groupValues[3].toDecimal()?.let { value ->
                CurrencyToken(value, match.groupValues[1].isNotBlank(), false, match.range.first)
            }
        }
        val joinedOcr = joinedOcrCurrencyPattern.findAll(normalizedText).mapNotNull { match ->
            match.groupValues[3].toDecimal()?.let { value ->
                CurrencyToken(value, match.groupValues[1].isNotBlank(), true, match.range.first)
            }
        }
        val compactOcr = compactOcrCurrencyPattern.findAll(normalizedText).mapNotNull { match ->
            match.groupValues[3].toCentsDecimal()?.let { value ->
                CurrencyToken(value, match.groupValues[1].isNotBlank(), true, match.range.first)
            }
        }
        return (certain + uncertain + joinedOcr + compactOcr).sortedBy { it.startIndex }.toList()
    }

    fun parseCurrency(text: String): BigDecimal? = findCurrencyTokens(text).firstOrNull()?.value

    fun findStandaloneDecimalTokens(text: String): List<CurrencyToken> =
        standaloneDecimalPattern.findAll(text.normalizeNumericSpacing()).mapNotNull { match ->
            match.groupValues[1].toDecimal()?.let { value ->
                CurrencyToken(
                    value = value,
                    promotional = false,
                    markerCertain = false,
                    startIndex = match.range.first,
                )
            }
        }.toList()

    fun parseDistance(text: String): BigDecimal? =
        distancePattern.find(text.normalizeNumericSpacing())?.groupValues?.get(1)?.toDecimal()

    fun parseDeliveryDistance(text: String): BigDecimal? =
        deliveryDistancePattern.find(text.normalizeNumericSpacing())
            ?.groupValues
            ?.get(1)
            ?.replace("~", "")
            ?.replace("≈", "")
            ?.toDecimal()
            ?.abs()

    private fun String.normalizeNumericSpacing(): String =
        replace(Regex("(?<=\\d)\\s*([,.:])\\s*(?=\\d)"), "$1")

    private fun String.normalizeCurrencySpacing(): String =
        normalizeNumericSpacing().replace(
            Regex("([B฿])\\s*([1-9][0-9]{0,2})\\s+([0-9]{3}(?:\\.[0-9]{1,2}))", RegexOption.IGNORE_CASE),
            "$1$2,$3",
        )

    private fun String.toDecimal(): BigDecimal? =
        replace(",", "")
            .replace(':', '.')
            .takeIf { it.isNotBlank() }
            ?.let { runCatching { BigDecimal(it) }.getOrNull() }

    private fun String.toCentsDecimal(): BigDecimal? =
        dropLast(2).plus(".").plus(takeLast(2)).toDecimal()
}

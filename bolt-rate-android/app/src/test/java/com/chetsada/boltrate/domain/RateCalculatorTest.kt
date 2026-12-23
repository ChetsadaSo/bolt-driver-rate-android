package com.chetsada.boltrate.domain

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RateCalculatorTest {
    @Test
    fun `calculates the three approved Bolt examples`() {
        val cases = listOf(
            Example("1520.20", "0.5", "264.1", "264.6", "5.75"),
            Example("953.63", "5.4", "135.2", "140.6", "6.78"),
            Example("872.45", "1.3", "73", "74.3", "11.74"),
        )

        cases.forEach { example ->
            val result = RateCalculator.calculate(
                OfferValues(
                    fare = example.fare.bd(),
                    pickupKm = example.pickup.bd(),
                    tripKm = example.trip.bd(),
                    explicitTotalKm = null,
                ),
            ).getOrThrow()

            assertEquals(example.total.bd(), result.totalKm)
            assertEquals(example.rate.bd(), result.bahtPerKm)
        }
    }

    @Test
    fun `uses verified explicit total instead of adding route legs`() {
        val result = RateCalculator.calculate(
            OfferValues(
                fare = "100".bd(),
                pickupKm = "1".bd(),
                tripKm = "2".bd(),
                explicitTotalKm = "10".bd(),
            ),
        ).getOrThrow()

        assertEquals("10".bd(), result.totalKm)
        assertEquals("10.00".bd(), result.bahtPerKm)
    }

    @Test
    fun `rounds baht per kilometre half up to two decimals`() {
        val result = RateCalculator.calculate(
            OfferValues(
                fare = "1".bd(),
                pickupKm = "1".bd(),
                tripKm = "5".bd(),
                explicitTotalKm = null,
            ),
        ).getOrThrow()

        assertEquals("0.17".bd(), result.bahtPerKm)
    }

    @Test
    fun `rejects non-positive fare and distances`() {
        val invalid = listOf(
            OfferValues("0".bd(), "1".bd(), "1".bd(), null),
            OfferValues("10".bd(), "-1".bd(), "2".bd(), null),
            OfferValues("10".bd(), "0".bd(), "0".bd(), null),
            OfferValues("10".bd(), null, null, null),
        )

        invalid.forEach { assertTrue(RateCalculator.calculate(it).isFailure) }
    }

    private data class Example(
        val fare: String,
        val pickup: String,
        val trip: String,
        val total: String,
        val rate: String,
    )

    private fun String.bd(): BigDecimal = BigDecimal(this)
}

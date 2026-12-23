package com.chetsada.boltrate.domain

import java.math.BigDecimal
import java.math.RoundingMode

object RateCalculator {
    fun calculate(values: OfferValues): Result<RateResult> = runCatching {
        require(values.fare > BigDecimal.ZERO) { "Fare must be positive" }

        val total = values.explicitTotalKm ?: run {
            val pickup = requireNotNull(values.pickupKm) { "Pickup distance is required" }
            val trip = requireNotNull(values.tripKm) { "Trip distance is required" }
            require(pickup >= BigDecimal.ZERO) { "Pickup distance cannot be negative" }
            require(trip >= BigDecimal.ZERO) { "Trip distance cannot be negative" }
            pickup + trip
        }

        require(total > BigDecimal.ZERO) { "Total distance must be positive" }

        RateResult(
            totalKm = total,
            bahtPerKm = values.fare.divide(total, 2, RoundingMode.HALF_UP),
        )
    }
}

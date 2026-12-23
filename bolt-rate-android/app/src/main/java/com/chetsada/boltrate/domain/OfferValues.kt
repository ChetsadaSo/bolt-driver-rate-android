package com.chetsada.boltrate.domain

import java.math.BigDecimal

data class OfferValues(
    val fare: BigDecimal,
    val pickupKm: BigDecimal?,
    val tripKm: BigDecimal?,
    val explicitTotalKm: BigDecimal?,
)

data class RateResult(
    val totalKm: BigDecimal,
    val bahtPerKm: BigDecimal,
)

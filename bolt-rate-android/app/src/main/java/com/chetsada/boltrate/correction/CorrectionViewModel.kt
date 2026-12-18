package com.chetsada.boltrate.correction

import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateCalculator
import java.math.BigDecimal

data class CorrectionUiState(
    val fare: String,
    val pickup: String,
    val trip: String,
    val total: String,
    val rate: String,
    val totalEditable: Boolean,
    val error: String?,
)

class CorrectionViewModel(initialValues: OfferValues) {
    private val usesExplicitTotal = initialValues.explicitTotalKm != null

    var state = CorrectionUiState(
        fare = initialValues.fare.plain(),
        pickup = initialValues.pickupKm?.plain().orEmpty(),
        trip = initialValues.tripKm?.plain().orEmpty(),
        total = (
            initialValues.explicitTotalKm
                ?: initialValues.pickupKm?.add(initialValues.tripKm ?: BigDecimal.ZERO)
            )?.plain().orEmpty(),
        rate = "",
        totalEditable = usesExplicitTotal,
        error = null,
    )
        private set

    init {
        recalculate()
    }

    fun updateFare(value: String) {
        state = state.copy(fare = value)
        recalculate()
    }

    fun updatePickup(value: String) {
        state = state.copy(pickup = value)
        recalculate()
    }

    fun updateTrip(value: String) {
        state = state.copy(trip = value)
        recalculate()
    }

    fun updateTotal(value: String) {
        if (!usesExplicitTotal) return
        state = state.copy(total = value)
        recalculate()
    }

    fun currentValues(): OfferValues? = parsedValues()

    private fun recalculate() {
        val values = parsedValues()
        if (values == null) {
            state = state.copy(rate = "", error = INVALID_DATA)
            return
        }

        val result = RateCalculator.calculate(values).getOrNull()
        if (result == null) {
            state = state.copy(
                total = if (usesExplicitTotal) state.total else sumText(values),
                rate = "",
                error = INVALID_DATA,
            )
            return
        }

        state = state.copy(
            total = result.totalKm.plain(),
            rate = result.bahtPerKm.toPlainString(),
            error = null,
        )
    }

    private fun parsedValues(): OfferValues? {
        val fare = state.fare.decimalOrNull() ?: return null
        val pickup = state.pickup.decimalOrNull()
        val trip = state.trip.decimalOrNull()
        val total = if (usesExplicitTotal) state.total.decimalOrNull() ?: return null else null
        if (!usesExplicitTotal && (pickup == null || trip == null)) return null
        return OfferValues(fare, pickup, trip, total)
    }

    private fun sumText(values: OfferValues): String =
        values.pickupKm?.add(values.tripKm ?: BigDecimal.ZERO)?.plain().orEmpty()

    private fun String.decimalOrNull(): BigDecimal? =
        trim().takeIf { it.isNotEmpty() }?.let { runCatching { BigDecimal(it) }.getOrNull() }

    private fun BigDecimal.plain(): String = stripTrailingZeros().toPlainString()

    private companion object {
        const val INVALID_DATA = "ข้อมูลไม่ถูกต้อง"
    }
}

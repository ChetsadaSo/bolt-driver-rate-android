package com.chetsada.boltrate.correction

import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectionViewModelTest {
    @Test
    fun `recalculates summed total after pickup and trip edits`() {
        val viewModel = CorrectionViewModel(summedValues())

        viewModel.updatePickup("2")
        viewModel.updateTrip("73")

        assertEquals("75", viewModel.state.total)
        assertEquals("11.63", viewModel.state.rate)
        assertFalse(viewModel.state.totalEditable)
        assertNull(viewModel.state.error)
    }

    @Test
    fun `uses editable explicit total as authoritative distance`() {
        val viewModel = CorrectionViewModel(
            OfferValues(
                fare = BigDecimal("100"),
                pickupKm = BigDecimal("1"),
                tripKm = BigDecimal("2"),
                explicitTotalKm = BigDecimal("10"),
            ),
        )

        viewModel.updateTotal("8")
        viewModel.updatePickup("99")

        assertTrue(viewModel.state.totalEditable)
        assertEquals("8", viewModel.state.total)
        assertEquals("12.50", viewModel.state.rate)
    }

    @Test
    fun `shows error for empty malformed or zero values`() {
        val viewModel = CorrectionViewModel(summedValues())

        viewModel.updateFare("")
        assertEquals("ข้อมูลไม่ถูกต้อง", viewModel.state.error)

        viewModel.updateFare("abc")
        assertEquals("ข้อมูลไม่ถูกต้อง", viewModel.state.error)

        viewModel.updateFare("100")
        viewModel.updatePickup("0")
        viewModel.updateTrip("0")
        assertEquals("ข้อมูลไม่ถูกต้อง", viewModel.state.error)
    }

    @Test
    fun `formats initial decimals without unnecessary trailing zeros`() {
        val state = CorrectionViewModel(summedValues()).state

        assertEquals("872.45", state.fare)
        assertEquals("1.3", state.pickup)
        assertEquals("73", state.trip)
        assertEquals("74.3", state.total)
        assertEquals("11.74", state.rate)
    }

    private fun summedValues() = OfferValues(
        fare = BigDecimal("872.45"),
        pickupKm = BigDecimal("1.3"),
        tripKm = BigDecimal("73"),
        explicitTotalKm = null,
    )
}

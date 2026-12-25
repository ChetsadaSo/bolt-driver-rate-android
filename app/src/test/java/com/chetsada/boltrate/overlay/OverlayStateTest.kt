package com.chetsada.boltrate.overlay

import com.chetsada.boltrate.domain.OfferValues
import com.chetsada.boltrate.domain.RateResult
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayStateTest {
    @Test
    fun `moves through hidden analysing result and back to idle`() {
        val machine = OverlayStateMachine()

        machine.hideForCapture()
        assertEquals(OverlayMode.Hidden, machine.mode)

        machine.showAnalysing()
        assertEquals(OverlayMode.Analysing, machine.mode)

        machine.showResult(result(), values(), nowMillis = 1_000, durationMillis = 4_000)
        assertTrue(machine.mode is OverlayMode.Result)

        machine.tick(nowMillis = 4_999)
        assertTrue(machine.mode is OverlayMode.Result)

        machine.tick(nowMillis = 5_000)
        assertEquals(OverlayMode.Idle, machine.mode)
    }

    @Test
    fun `error remains until collapse`() {
        val machine = OverlayStateMachine()

        machine.showError("อ่านข้อมูลไม่ครบ")
        assertEquals(OverlayMode.Error("อ่านข้อมูลไม่ครบ"), machine.mode)

        machine.collapse()
        assertEquals(OverlayMode.Idle, machine.mode)
    }

    @Test
    fun `review keeps editable suggestion available`() {
        val machine = OverlayStateMachine()

        machine.showReview(values())

        assertEquals(OverlayMode.Review(values()), machine.mode)
    }

    @Test
    fun `correction mode keeps the values shown in the floating editor`() {
        val machine = OverlayStateMachine()

        machine.showCorrection(values())

        assertEquals(OverlayMode.Correction(values()), machine.mode)
    }

    private fun result() = RateResult(BigDecimal("74.3"), BigDecimal("11.74"))

    private fun values() = OfferValues(
        fare = BigDecimal("872.45"),
        pickupKm = BigDecimal("1.3"),
        tripKm = BigDecimal("73"),
        explicitTotalKm = null,
    )
}

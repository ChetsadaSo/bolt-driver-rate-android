package com.chetsada.boltrate.overlay

import com.chetsada.boltrate.domain.OfferValues
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayInteractionTest {
    @Test
    fun `short tap always requests a fresh analysis when values are remembered`() {
        var analysisCalls = 0
        var edited: OfferValues? = null
        val router = OverlayInteractionRouter(
            onAnalyze = { analysisCalls += 1 },
            onEdit = { edited = it },
        )
        router.remember(values())

        router.onShortTap()

        assertEquals(1, analysisCalls)
        assertNull(edited)
    }

    @Test
    fun `long press edits only after values have been recognized`() {
        var edited: OfferValues? = null
        val router = OverlayInteractionRouter(onAnalyze = {}, onEdit = { edited = it })

        assertFalse(router.onLongPress())

        router.remember(values())

        assertTrue(router.onLongPress())
        assertEquals(values(), edited)
    }

    @Test
    fun `drag cancels both tap and long press`() {
        val detector = OverlayGestureDetector(touchSlop = 8f)

        detector.onDown(20f, 20f)
        detector.onMove(40f, 20f)

        assertTrue(detector.isDragging)
        assertNull(detector.onLongPress())
        assertNull(detector.onUp())
    }

    @Test
    fun `long press fires once and suppresses short tap on release`() {
        val detector = OverlayGestureDetector(touchSlop = 8f)

        detector.onDown(20f, 20f)

        assertEquals(OverlayGestureAction.LONG_PRESS, detector.onLongPress())
        assertNull(detector.onLongPress())
        assertNull(detector.onUp())
    }

    @Test
    fun `stationary release is a short tap`() {
        val detector = OverlayGestureDetector(touchSlop = 8f)

        detector.onDown(20f, 20f)

        assertEquals(OverlayGestureAction.SHORT_TAP, detector.onUp())
    }

    private fun values() = OfferValues(
        fare = BigDecimal("390.29"),
        pickupKm = BigDecimal("2.6"),
        tripKm = BigDecimal("59.5"),
        explicitTotalKm = null,
    )
}

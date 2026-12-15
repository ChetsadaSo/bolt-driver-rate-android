package com.chetsada.boltrate.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeRailTest {
    @Test
    fun `snaps to nearest left or right rail`() {
        val display = IntRect(0, 0, 1080, 2400)
        val overlay = IntSize(100, 100)

        assertEquals(IntPoint(8, 900), SafeRail.clamp(IntPoint(100, 900), display, overlay))
        assertEquals(IntPoint(972, 900), SafeRail.clamp(IntPoint(900, 900), display, overlay))
    }

    @Test
    fun `clamps away from upper reject and lower accept areas`() {
        val display = IntRect(0, 0, 1080, 2400)
        val overlay = IntSize(100, 100)

        assertEquals(IntPoint(8, 480), SafeRail.clamp(IntPoint(0, 0), display, overlay))
        assertEquals(IntPoint(8, 1580), SafeRail.clamp(IntPoint(0, 2300), display, overlay))
    }

    @Test
    fun `uses relative safe band after rotation`() {
        val display = IntRect(0, 0, 2400, 1080)
        val overlay = IntSize(100, 100)

        assertEquals(IntPoint(2292, 216), SafeRail.clamp(IntPoint(2200, 20), display, overlay))
        assertEquals(IntPoint(2292, 656), SafeRail.clamp(IntPoint(2200, 1000), display, overlay))
    }

    @Test
    fun `centres vertically when display is too small for the safe band`() {
        val display = IntRect(0, 0, 200, 200)
        val overlay = IntSize(120, 120)

        assertEquals(IntPoint(8, 40), SafeRail.clamp(IntPoint(0, 190), display, overlay))
    }
}

package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSurfaceSizeTest {
    @Test
    fun `selected app dimensions replace initial whole display dimensions`() {
        val size = CaptureSurfaceSize(width = 592, height = 1280)

        assertTrue(size.update(width = 592, height = 1176))
        assertEquals(592, size.width)
        assertEquals(1176, size.height)
    }

    @Test
    fun `invalid and duplicate resize callbacks do not recreate the surface`() {
        val size = CaptureSurfaceSize(width = 592, height = 1176)

        assertFalse(size.update(width = 0, height = 1176))
        assertFalse(size.update(width = 592, height = -1))
        assertFalse(size.update(width = 592, height = 1176))
        assertEquals(592, size.width)
        assertEquals(1176, size.height)
    }
}

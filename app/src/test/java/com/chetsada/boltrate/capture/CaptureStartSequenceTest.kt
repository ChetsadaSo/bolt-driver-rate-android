package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureStartSequenceTest {
    @Test
    fun `hides the overlay then requests a frame in the same turn`() {
        val events = mutableListOf<String>()

        CaptureStartSequence.start(
            hideOverlay = { events += "hidden" },
            requestFrame = { events += "frame-requested" },
        )

        assertEquals(listOf("hidden", "frame-requested"), events)
    }
}

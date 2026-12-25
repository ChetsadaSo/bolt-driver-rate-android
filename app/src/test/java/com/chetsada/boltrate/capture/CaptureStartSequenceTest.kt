package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureStartSequenceTest {
    @Test
    fun `arms the frame request before hiding the overlay`() {
        val events = mutableListOf<String>()

        CaptureStartSequence.start(
            hideOverlay = { events += "hidden" },
            requestFrame = { onArmed ->
                events += "frame-armed"
                onArmed()
            },
        )

        assertEquals(listOf("frame-armed", "hidden"), events)
    }
}

package com.chetsada.boltrate.capture

import com.chetsada.boltrate.setup.CaptureState
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureStatusStoreTest {
    @Test
    fun `publishes asynchronous service transitions`() {
        val store = CaptureStatusStore()

        store.update(CaptureState.RUNNING)
        assertEquals(CaptureState.RUNNING, store.states.value)

        store.update(CaptureState.STOPPED)
        assertEquals(CaptureState.STOPPED, store.states.value)
    }
}

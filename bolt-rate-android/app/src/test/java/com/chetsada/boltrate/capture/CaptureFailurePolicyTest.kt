package com.chetsada.boltrate.capture

import java.util.concurrent.CancellationException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureFailurePolicyTest {
    @Test
    fun `does not render failures after shutdown or cancellation`() {
        assertFalse(CaptureFailurePolicy.shouldRender(IllegalStateException(), shuttingDown = true))
        assertFalse(CaptureFailurePolicy.shouldRender(CancellationException(), shuttingDown = false))
        assertTrue(CaptureFailurePolicy.shouldRender(IllegalStateException(), shuttingDown = false))
    }
}

package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSessionCoordinatorTest {
    @Test
    fun `denied consent returns session to stopped`() {
        val coordinator = CaptureSessionCoordinator()

        coordinator.requestConsent()
        coordinator.onConsentResult(granted = false, tokenId = null)

        assertEquals(CaptureSessionState.Stopped, coordinator.state)
    }

    @Test
    fun `accepted consent activates one virtual display`() {
        val coordinator = CaptureSessionCoordinator()

        coordinator.requestConsent()
        coordinator.onConsentResult(granted = true, tokenId = "token-1")

        assertTrue(coordinator.beginProjection("token-1"))
        assertEquals(CaptureSessionState.Active, coordinator.state)
    }

    @Test
    fun `refuses a second virtual display from the same token`() {
        val coordinator = CaptureSessionCoordinator()
        coordinator.requestConsent()
        coordinator.onConsentResult(granted = true, tokenId = "token-1")
        assertTrue(coordinator.beginProjection("token-1"))

        assertFalse(coordinator.beginProjection("token-1"))
        assertEquals(
            CaptureSessionState.NeedsConsent(CaptureFailure.TokenAlreadyUsed),
            coordinator.state,
        )
    }

    @Test
    fun `projection revocation requires fresh consent`() {
        val coordinator = activeCoordinator()

        coordinator.onProjectionRevoked()

        assertEquals(
            CaptureSessionState.NeedsConsent(CaptureFailure.ProjectionRevoked),
            coordinator.state,
        )
    }

    @Test
    fun `blank frame reports error without inventing an analysis`() {
        val coordinator = activeCoordinator()
        assertTrue(coordinator.onAnalyzeRequested())

        coordinator.onFrameResult(hasFrame = false)

        assertEquals(CaptureSessionState.Error(CaptureFailure.BlankFrame), coordinator.state)
    }

    @Test
    fun `keeps session busy until OCR analysis finishes`() {
        val coordinator = activeCoordinator()
        assertTrue(coordinator.onAnalyzeRequested())

        coordinator.onFrameResult(hasFrame = true)
        assertEquals(CaptureSessionState.Analysing, coordinator.state)
        assertFalse(coordinator.onAnalyzeRequested())

        coordinator.onAnalysisFinished()
        assertEquals(CaptureSessionState.Active, coordinator.state)
    }

    @Test
    fun `notification stop action stops active capture`() {
        val coordinator = activeCoordinator()

        coordinator.onStopRequested()

        assertEquals(CaptureSessionState.Stopped, coordinator.state)
    }

    @Test
    fun `blank frame can be retried in the same active session`() {
        val coordinator = activeCoordinator()
        assertTrue(coordinator.onAnalyzeRequested())
        coordinator.onFrameResult(hasFrame = false)

        assertTrue(coordinator.onAnalyzeRequested())
        assertEquals(CaptureSessionState.Analysing, coordinator.state)
    }

    private fun activeCoordinator() = CaptureSessionCoordinator().apply {
        requestConsent()
        onConsentResult(granted = true, tokenId = "token-1")
        beginProjection("token-1")
    }
}

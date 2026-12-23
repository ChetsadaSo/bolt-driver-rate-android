package com.chetsada.boltrate.setup

import com.chetsada.boltrate.settings.ButtonSize
import com.chetsada.boltrate.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupViewModelTest {
    @Test
    fun `requests overlay permission before capture`() {
        val fixture = fixture(overlayGranted = false, captureState = CaptureState.STOPPED)

        assertEquals(SetupAction.RequestOverlayPermission, fixture.viewModel.onPrimaryAction())
        assertFalse(fixture.viewModel.uiState.overlayGranted)
    }

    @Test
    fun `requests capture when overlay is granted and session is stopped`() {
        val fixture = fixture(overlayGranted = true, captureState = CaptureState.STOPPED)

        assertEquals(SetupAction.RequestCapturePermission, fixture.viewModel.onPrimaryAction())
        assertTrue(fixture.viewModel.uiState.overlayGranted)
        assertEquals(CaptureState.STOPPED, fixture.viewModel.uiState.captureState)
    }

    @Test
    fun `stops a running capture session`() {
        val fixture = fixture(overlayGranted = true, captureState = CaptureState.RUNNING)

        assertEquals(SetupAction.None, fixture.viewModel.onPrimaryAction())
        assertEquals(1, fixture.session.stopCalls)
        assertEquals(CaptureState.STOPPED, fixture.viewModel.uiState.captureState)
    }

    @Test
    fun `requests fresh capture consent after projection is revoked`() {
        val fixture = fixture(overlayGranted = true, captureState = CaptureState.REVOKED)

        assertEquals(SetupAction.RequestCapturePermission, fixture.viewModel.onPrimaryAction())
    }

    @Test
    fun `updates button size duration and resets position`() {
        val fixture = fixture(overlayGranted = true, captureState = CaptureState.STOPPED)

        fixture.viewModel.setButtonSize(ButtonSize.LARGE)
        fixture.viewModel.setResultDurationSeconds(6)
        fixture.viewModel.resetOverlayPosition()

        assertEquals(ButtonSize.LARGE, fixture.settings.buttonSize)
        assertEquals(6, fixture.settings.resultDurationSeconds)
        assertEquals(1, fixture.settings.resetCalls)
        assertEquals(ButtonSize.LARGE, fixture.viewModel.uiState.buttonSize)
        assertEquals(6, fixture.viewModel.uiState.resultDurationSeconds)
    }

    private fun fixture(
        overlayGranted: Boolean,
        captureState: CaptureState,
    ): Fixture {
        val permission = FakePermissionGateway(overlayGranted)
        val session = FakeSessionGateway(captureState)
        val settings = FakeSettings()
        return Fixture(
            viewModel = SetupViewModel(permission, session, settings),
            session = session,
            settings = settings,
        )
    }

    private data class Fixture(
        val viewModel: SetupViewModel,
        val session: FakeSessionGateway,
        val settings: FakeSettings,
    )

    private class FakePermissionGateway(var granted: Boolean) : OverlayPermissionGateway {
        override fun isOverlayGranted(): Boolean = granted
    }

    private class FakeSessionGateway(initial: CaptureState) : CaptureSessionGateway {
        override var state: CaptureState = initial
        var stopCalls = 0

        override fun stop() {
            stopCalls += 1
            state = CaptureState.STOPPED
        }
    }

    private class FakeSettings : SettingsStore {
        override var buttonSize: ButtonSize = ButtonSize.MEDIUM
        override var resultDurationSeconds: Int = 4
        var resetCalls = 0

        override fun resetOverlayPosition() {
            resetCalls += 1
        }
    }
}

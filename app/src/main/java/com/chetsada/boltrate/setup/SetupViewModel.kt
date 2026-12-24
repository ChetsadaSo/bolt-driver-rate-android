package com.chetsada.boltrate.setup

import com.chetsada.boltrate.settings.ButtonSize
import com.chetsada.boltrate.settings.SettingsStore

class SetupViewModel(
    private val permissionGateway: OverlayPermissionGateway,
    private val sessionGateway: CaptureSessionGateway,
    private val settings: SettingsStore,
) {
    var uiState: SetupUiState = readState()
        private set

    fun refresh() {
        uiState = readState()
    }

    fun onPrimaryAction(): SetupAction = when {
        !permissionGateway.isOverlayGranted() -> SetupAction.RequestOverlayPermission
        sessionGateway.state == CaptureState.RUNNING -> {
            sessionGateway.stop()
            refresh()
            SetupAction.None
        }
        else -> SetupAction.RequestCapturePermission
    }

    fun setButtonSize(size: ButtonSize) {
        settings.buttonSize = size
        refresh()
    }

    fun setResultDurationSeconds(seconds: Int) {
        settings.resultDurationSeconds = seconds
        refresh()
    }

    fun resetOverlayPosition() {
        settings.resetOverlayPosition()
    }

    private fun readState() = SetupUiState(
        overlayGranted = permissionGateway.isOverlayGranted(),
        captureState = sessionGateway.state,
        buttonSize = settings.buttonSize,
        resultDurationSeconds = settings.resultDurationSeconds,
    )
}

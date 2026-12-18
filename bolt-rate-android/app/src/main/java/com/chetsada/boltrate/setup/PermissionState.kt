package com.chetsada.boltrate.setup

import com.chetsada.boltrate.settings.ButtonSize

enum class CaptureState { STOPPED, RUNNING, REVOKED }

sealed interface SetupAction {
    data object RequestOverlayPermission : SetupAction
    data object RequestCapturePermission : SetupAction
    data object None : SetupAction
}

interface OverlayPermissionGateway {
    fun isOverlayGranted(): Boolean
}

interface CaptureSessionGateway {
    val state: CaptureState
    fun stop()
}

data class SetupUiState(
    val overlayGranted: Boolean,
    val captureState: CaptureState,
    val buttonSize: ButtonSize,
    val resultDurationSeconds: Int,
)

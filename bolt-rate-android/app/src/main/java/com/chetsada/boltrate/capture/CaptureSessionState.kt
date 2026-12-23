package com.chetsada.boltrate.capture

enum class CaptureFailure {
    TokenAlreadyUsed,
    ProjectionRevoked,
    BlankFrame,
    InvalidToken,
}

sealed interface CaptureSessionState {
    data object Stopped : CaptureSessionState
    data object AwaitingConsent : CaptureSessionState
    data class Ready(val tokenId: String) : CaptureSessionState
    data object Active : CaptureSessionState
    data object Analysing : CaptureSessionState
    data class NeedsConsent(val failure: CaptureFailure) : CaptureSessionState
    data class Error(val failure: CaptureFailure) : CaptureSessionState
}

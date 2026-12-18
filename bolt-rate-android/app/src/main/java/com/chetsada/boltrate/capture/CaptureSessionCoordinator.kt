package com.chetsada.boltrate.capture

class CaptureSessionCoordinator {
    private val usedTokens = mutableSetOf<String>()

    var state: CaptureSessionState = CaptureSessionState.Stopped
        private set

    fun requestConsent() {
        state = CaptureSessionState.AwaitingConsent
    }

    fun onConsentResult(granted: Boolean, tokenId: String?) {
        state = if (granted && tokenId != null) {
            CaptureSessionState.Ready(tokenId)
        } else {
            CaptureSessionState.Stopped
        }
    }

    fun beginProjection(tokenId: String): Boolean {
        if (tokenId in usedTokens) {
            state = CaptureSessionState.NeedsConsent(CaptureFailure.TokenAlreadyUsed)
            return false
        }

        val ready = state as? CaptureSessionState.Ready
        if (ready?.tokenId != tokenId) {
            state = CaptureSessionState.NeedsConsent(CaptureFailure.InvalidToken)
            return false
        }

        usedTokens += tokenId
        state = CaptureSessionState.Active
        return true
    }

    fun onAnalyzeRequested(): Boolean {
        val retryable = state == CaptureSessionState.Error(CaptureFailure.BlankFrame)
        if (state != CaptureSessionState.Active && !retryable) return false
        state = CaptureSessionState.Analysing
        return true
    }

    fun onFrameResult(hasFrame: Boolean) {
        if (state != CaptureSessionState.Analysing) return
        state = if (hasFrame) {
            CaptureSessionState.Analysing
        } else {
            CaptureSessionState.Error(CaptureFailure.BlankFrame)
        }
    }

    fun onAnalysisFinished() {
        if (state == CaptureSessionState.Analysing) state = CaptureSessionState.Active
    }

    fun onProjectionRevoked() {
        state = CaptureSessionState.NeedsConsent(CaptureFailure.ProjectionRevoked)
    }

    fun onStopRequested() {
        state = CaptureSessionState.Stopped
    }
}

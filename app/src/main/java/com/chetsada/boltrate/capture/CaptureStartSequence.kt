package com.chetsada.boltrate.capture

object CaptureStartSequence {
    fun start(
        hideOverlay: () -> Unit,
        requestFrame: (onArmed: () -> Unit) -> Unit,
    ) {
        requestFrame(hideOverlay)
    }
}

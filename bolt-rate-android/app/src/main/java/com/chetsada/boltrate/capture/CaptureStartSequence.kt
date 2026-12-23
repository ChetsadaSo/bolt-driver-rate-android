package com.chetsada.boltrate.capture

object CaptureStartSequence {
    fun start(
        hideOverlay: () -> Unit,
        requestFrame: () -> Unit,
    ) {
        hideOverlay()
        requestFrame()
    }
}

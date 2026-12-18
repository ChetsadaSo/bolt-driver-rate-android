package com.chetsada.boltrate.capture

import java.util.concurrent.CancellationException

object CaptureFailurePolicy {
    fun shouldRender(error: Throwable, shuttingDown: Boolean): Boolean =
        !shuttingDown && error !is CancellationException
}

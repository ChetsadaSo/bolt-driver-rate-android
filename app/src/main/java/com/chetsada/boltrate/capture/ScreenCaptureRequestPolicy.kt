package com.chetsada.boltrate.capture

enum class CaptureScope {
    USER_CHOICE,
    DEFAULT_DISPLAY,
}

object ScreenCaptureRequestPolicy {
    @Suppress("UNUSED_PARAMETER")
    fun scopeForSdk(sdkInt: Int): CaptureScope = CaptureScope.USER_CHOICE
}

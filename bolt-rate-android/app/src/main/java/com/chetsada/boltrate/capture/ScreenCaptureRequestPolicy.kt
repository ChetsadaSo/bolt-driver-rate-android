package com.chetsada.boltrate.capture

enum class CaptureScope {
    USER_CHOICE,
    DEFAULT_DISPLAY,
}

object ScreenCaptureRequestPolicy {
    fun scopeForSdk(sdkInt: Int): CaptureScope =
        if (sdkInt >= 34) CaptureScope.DEFAULT_DISPLAY else CaptureScope.USER_CHOICE
}

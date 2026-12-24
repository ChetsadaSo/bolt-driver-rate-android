package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenCaptureRequestPolicyTest {
    @Test
    fun `Android 14 and newer request the whole display instead of the app picker`() {
        assertEquals(CaptureScope.DEFAULT_DISPLAY, ScreenCaptureRequestPolicy.scopeForSdk(34))
        assertEquals(CaptureScope.DEFAULT_DISPLAY, ScreenCaptureRequestPolicy.scopeForSdk(36))
    }

    @Test
    fun `older Android versions keep the compatible capture request`() {
        assertEquals(CaptureScope.USER_CHOICE, ScreenCaptureRequestPolicy.scopeForSdk(28))
        assertEquals(CaptureScope.USER_CHOICE, ScreenCaptureRequestPolicy.scopeForSdk(33))
    }
}

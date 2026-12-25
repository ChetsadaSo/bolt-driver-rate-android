package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenCaptureRequestPolicyTest {
    @Test
    fun `Android 14 and newer let the driver share only Bolt`() {
        assertEquals(CaptureScope.USER_CHOICE, ScreenCaptureRequestPolicy.scopeForSdk(34))
        assertEquals(CaptureScope.USER_CHOICE, ScreenCaptureRequestPolicy.scopeForSdk(36))
    }

    @Test
    fun `older Android versions keep the compatible user choice request`() {
        assertEquals(CaptureScope.USER_CHOICE, ScreenCaptureRequestPolicy.scopeForSdk(28))
        assertEquals(CaptureScope.USER_CHOICE, ScreenCaptureRequestPolicy.scopeForSdk(33))
    }
}

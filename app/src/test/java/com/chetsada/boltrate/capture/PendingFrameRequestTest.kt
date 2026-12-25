package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingFrameRequestTest {
    @Test
    fun `expires once after deadline and clears callback`() {
        val request = PendingFrameRequest<String>(timeoutMillis = 1_500)
        var delivered: String? = "not-called"

        assertTrue(request.start(nowMillis = 1_000) { delivered = it })
        assertNull(request.expire(nowMillis = 2_499))
        val expired = request.expire(nowMillis = 2_500)
        assertTrue(expired != null)
        expired?.invoke(null)
        assertNull(delivered)
        assertFalse(request.isPending)
        assertNull(request.expire(nowMillis = 3_000))
    }

    @Test
    fun `completion before deadline cancels expiry`() {
        val request = PendingFrameRequest<String>(timeoutMillis = 1_500)
        var delivered: String? = null
        request.start(nowMillis = 1_000) { delivered = it }

        request.complete()?.invoke("frame")

        assertEquals("frame", delivered)
        assertNull(request.expire(nowMillis = 3_000))
    }

    @Test
    fun `blank frame keeps waiting and the following content frame completes the request`() {
        val request = PendingFrameRequest<String>(timeoutMillis = 1_500)
        var delivered: String? = null
        request.start(nowMillis = 1_000) { delivered = it }

        assertFalse(request.deliverIfUsable("blank") { false })
        assertTrue(request.isPending)
        assertNull(delivered)

        assertTrue(request.deliverIfUsable("content") { true })
        assertFalse(request.isPending)
        assertEquals("content", delivered)
    }
}

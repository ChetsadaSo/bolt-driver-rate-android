package com.chetsada.boltrate.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LatestFrameStoreTest {
    @Test
    fun `replacement releases the old frame and snapshot returns a copy`() {
        val released = mutableListOf<String>()
        val store = LatestFrameStore<String>(released::add)

        store.replace("first")
        store.replace("second")

        assertEquals(listOf("first"), released)
        assertEquals("copy-of-second", store.snapshot { "copy-of-$it" })

        store.clear()
        assertEquals(listOf("first", "second"), released)
        assertNull(store.snapshot { "copy-of-$it" })
    }
}

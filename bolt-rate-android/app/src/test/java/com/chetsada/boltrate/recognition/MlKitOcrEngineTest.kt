package com.chetsada.boltrate.recognition

import org.junit.Assert.assertEquals
import org.junit.Test

class MlKitOcrEngineTest {
    @Test
    fun `uses real confidence and treats unavailable confidence conservatively`() {
        assertEquals(.82f, MlKitOcrEngine.normalizeConfidence(.82f))
        assertEquals(0f, MlKitOcrEngine.normalizeConfidence(-1f))
        assertEquals(0f, MlKitOcrEngine.normalizeConfidence(Float.NaN))
    }
}

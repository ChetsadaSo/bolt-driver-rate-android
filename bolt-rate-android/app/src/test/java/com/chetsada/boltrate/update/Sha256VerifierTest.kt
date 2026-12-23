package com.chetsada.boltrate.update

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Sha256VerifierTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `accepts the expected file digest and rejects another digest`() {
        val file: File = temporaryFolder.newFile("update.apk").apply {
            writeText("bolt-rate-update")
        }

        assertTrue(
            Sha256Verifier.matches(
                file,
                "bf56a68a767353f2b2243572770272e0f96262d00e2686af377aa49e45acfe99",
            ),
        )
        assertFalse(Sha256Verifier.matches(file, "0".repeat(64)))
    }
}

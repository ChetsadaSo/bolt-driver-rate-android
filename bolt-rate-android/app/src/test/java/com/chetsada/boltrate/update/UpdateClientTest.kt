package com.chetsada.boltrate.update

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateClientTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `checks the fixed manifest endpoint and returns its release`() = runBlocking {
        val transport = FakeUpdateTransport(
            manifest = """
                {"versionCode":2,"versionName":"0.2.0","apkUrl":"https://example.com/app.apk","sha256":"${DIGEST}"}
            """.trimIndent(),
            apkContents = "bolt-rate-update",
        )
        val client = UpdateClient(transport)

        val release = client.check().getOrThrow()

        assertEquals(2, release.versionCode)
        assertEquals(UpdateClient.MANIFEST_URL, transport.requestedTextUrl)
    }

    @Test
    fun `downloads a verified APK`() = runBlocking {
        val transport = FakeUpdateTransport("{}", "bolt-rate-update")
        val destination = temporaryFolder.newFile("valid.apk")
        val client = UpdateClient(transport)

        val result = client.download(release(), destination)

        assertEquals(destination, result.getOrThrow())
        assertEquals("https://example.com/app.apk", transport.requestedDownloadUrl)
        assertEquals("bolt-rate-update", destination.readText())
    }

    @Test
    fun `deletes an APK whose digest does not match`() = runBlocking {
        val transport = FakeUpdateTransport("{}", "tampered")
        val destination = temporaryFolder.newFile("invalid.apk")
        val client = UpdateClient(transport)

        val result = client.download(release(), destination)

        assertTrue(result.isFailure)
        assertFalse(destination.exists())
    }

    private fun release() = UpdateRelease(2, "0.2.0", "https://example.com/app.apk", DIGEST)

    private class FakeUpdateTransport(
        private val manifest: String,
        private val apkContents: String,
    ) : UpdateTransport {
        var requestedTextUrl: String? = null
        var requestedDownloadUrl: String? = null

        override suspend fun readText(url: String): String {
            requestedTextUrl = url
            return manifest
        }

        override suspend fun download(url: String, destination: File) {
            requestedDownloadUrl = url
            destination.writeText(apkContents)
        }
    }

    private companion object {
        const val DIGEST = "bf56a68a767353f2b2243572770272e0f96262d00e2686af377aa49e45acfe99"
    }
}

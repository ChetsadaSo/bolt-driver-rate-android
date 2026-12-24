package com.chetsada.boltrate.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestParserTest {
    @Test
    fun `parses a complete HTTPS update manifest`() {
        val release = UpdateManifestParser.parse(
            """
            {
              "versionCode": 2,
              "versionName": "0.2.0",
              "apkUrl": "https://github.com/ChetsadaSo/bolt-driver-rate-android/releases/download/v0.2.0/bolt-rate.apk",
              "sha256": "384D70817E0F20B766491FC5214D72D0C9D0F523AC1DB97E7866D826E284FB06"
            }
            """.trimIndent(),
        ).getOrThrow()

        assertEquals(2, release.versionCode)
        assertEquals("0.2.0", release.versionName)
        assertEquals(
            "https://github.com/ChetsadaSo/bolt-driver-rate-android/releases/download/v0.2.0/bolt-rate.apk",
            release.apkUrl,
        )
        assertEquals(
            "384d70817e0f20b766491fc5214d72d0c9d0f523ac1db97e7866d826e284fb06",
            release.sha256,
        )
    }

    @Test
    fun `rejects insecure URLs and malformed digests`() {
        val insecure = UpdateManifestParser.parse(
            """{"versionCode":2,"versionName":"0.2.0","apkUrl":"http://example.com/app.apk","sha256":"${"a".repeat(64)}"}""",
        )
        val badDigest = UpdateManifestParser.parse(
            """{"versionCode":2,"versionName":"0.2.0","apkUrl":"https://example.com/app.apk","sha256":"1234"}""",
        )

        assertTrue(insecure.isFailure)
        assertTrue(badDigest.isFailure)
    }
}

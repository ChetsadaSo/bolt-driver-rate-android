package com.chetsada.boltrate.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
    private val release = UpdateRelease(
        versionCode = 2,
        versionName = "0.2.0",
        apkUrl = "https://example.com/app.apk",
        sha256 = "a".repeat(64),
    )

    @Test
    fun `offers only a release with a higher version code`() {
        assertTrue(UpdatePolicy.isNewer(currentVersionCode = 1, release))
        assertFalse(UpdatePolicy.isNewer(currentVersionCode = 2, release))
        assertFalse(UpdatePolicy.isNewer(currentVersionCode = 3, release))
    }
}

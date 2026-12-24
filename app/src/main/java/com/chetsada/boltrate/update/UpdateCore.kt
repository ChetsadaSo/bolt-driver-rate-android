package com.chetsada.boltrate.update

import java.io.File
import java.security.MessageDigest
import org.json.JSONObject

data class UpdateRelease(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
)

object UpdateManifestParser {
    fun parse(json: String): Result<UpdateRelease> = runCatching {
        val source = JSONObject(json)
        val versionCode = source.getInt("versionCode")
        val versionName = source.getString("versionName").trim()
        val apkUrl = source.getString("apkUrl").trim()
        val sha256 = source.getString("sha256").trim().lowercase()

        require(versionCode > 0) { "Version code must be positive" }
        require(versionName.isNotEmpty()) { "Version name is missing" }
        require(apkUrl.startsWith("https://")) { "Update URL must use HTTPS" }
        require(SHA_256.matches(sha256)) { "SHA-256 is invalid" }

        UpdateRelease(versionCode, versionName, apkUrl, sha256)
    }

    private val SHA_256 = Regex("[0-9a-f]{64}")
}

object UpdatePolicy {
    fun isNewer(currentVersionCode: Int, release: UpdateRelease): Boolean =
        release.versionCode > currentVersionCode
}

object Sha256Verifier {
    fun matches(file: File, expected: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        return actual.equals(expected, ignoreCase = true)
    }
}

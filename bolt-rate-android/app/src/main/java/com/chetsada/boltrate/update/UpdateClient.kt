package com.chetsada.boltrate.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface UpdateTransport {
    suspend fun readText(url: String): String
    suspend fun download(url: String, destination: File)
}

class UpdateClient(private val transport: UpdateTransport = HttpUpdateTransport()) {
    suspend fun check(): Result<UpdateRelease> = runCatching {
        UpdateManifestParser.parse(transport.readText(MANIFEST_URL)).getOrThrow()
    }

    suspend fun download(release: UpdateRelease, destination: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                destination.parentFile?.mkdirs()
                destination.delete()
                transport.download(release.apkUrl, destination)
                require(Sha256Verifier.matches(destination, release.sha256)) {
                    "Downloaded APK checksum does not match"
                }
                destination
            }.onFailure {
                destination.delete()
            }
        }

    companion object {
        const val MANIFEST_URL =
            "https://github.com/ChetsadaSo/bolt-driver-rate-android/releases/latest/download/update.json"
    }
}

class HttpUpdateTransport : UpdateTransport {
    override suspend fun readText(url: String): String = withContext(Dispatchers.IO) {
        connection(url).useConnection { connection ->
            connection.inputStream.bufferedReader().use { reader ->
                reader.readText().also { require(it.length <= MAX_MANIFEST_CHARS) }
            }
        }
    }

    override suspend fun download(url: String, destination: File) = withContext(Dispatchers.IO) {
        connection(url).useConnection { connection ->
            connection.inputStream.buffered().use { input ->
                destination.outputStream().buffered().use { output -> input.copyTo(output) }
            }
        }
        Unit
    }

    private fun connection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MILLIS
            readTimeout = READ_TIMEOUT_MILLIS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "BoltRate-Android-Updater")
        }

    private inline fun <T> HttpURLConnection.useConnection(block: (HttpURLConnection) -> T): T =
        try {
            val response = responseCode
            require(response in 200..299) { "Update server returned HTTP $response" }
            block(this)
        } finally {
            disconnect()
        }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 15_000
        const val READ_TIMEOUT_MILLIS = 60_000
        const val MAX_MANIFEST_CHARS = 64 * 1024
    }
}

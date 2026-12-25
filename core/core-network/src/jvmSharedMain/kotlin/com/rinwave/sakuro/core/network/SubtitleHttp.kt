package com.rinwave.sakuro.core.network

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal class SubtitleHttpRequest(
    val url: String,
    val headers: Map<String, String>,
    val body: String? = null,
    val followRedirects: Boolean = false,
)

internal class SubtitleHttpResponse(val status: Int, val body: ByteArray)

/** One blocking request; the body is read only when the status is a success. */
internal fun interface SubtitleHttp {
    fun execute(request: SubtitleHttpRequest): SubtitleHttpResponse
}

/** HTTPS only: requests carry the user's API key. */
internal object HttpsSubtitleHttp : SubtitleHttp {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_BYTES = 4 * 1024 * 1024
    private val success = 200..299

    override fun execute(request: SubtitleHttpRequest): SubtitleHttpResponse {
        val url = URL(request.url)
        require(url.protocol == "https" && url.host.isNotBlank())
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = request.followRedirects
            request.headers.forEach(connection::setRequestProperty)
            if (request.body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(request.body.encodeToByteArray()) }
            }
            val status = connection.responseCode
            return SubtitleHttpResponse(status, if (status in success) read(connection) else ByteArray(0))
        } finally {
            connection.disconnect()
        }
    }

    private fun read(connection: HttpsURLConnection): ByteArray = connection.inputStream.use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        val output = ByteArrayOutputStream()
        var count = input.read(buffer)
        while (count >= 0) {
            if (output.size() + count > MAX_BYTES) throw IOException("Response too large")
            output.write(buffer, 0, count)
            count = input.read(buffer)
        }
        output.toByteArray()
    }
}

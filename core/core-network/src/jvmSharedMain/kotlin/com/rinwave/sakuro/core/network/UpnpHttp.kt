package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.withCharset
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.runBlocking
import kotlinx.io.readByteArray
import okhttp3.HttpUrl
import java.util.concurrent.TimeUnit

/** The HTTP side of UPnP. Calls block and fail with [RemoteMediaException]. */
internal class UpnpHttp {

    private val streams = HttpMediaStreams()

    /** Descriptions and commands stay on the host they are meant for, so redirects are refused. */
    private val control = HttpClient(OkHttp) {
        followRedirects = false
        expectSuccess = false
        install(UserAgent) { agent = "Sakuro" }
        engine {
            config {
                followRedirects(false)
                followSslRedirects(false)
                connectTimeout(CONNECT_MS, TimeUnit.MILLISECONDS)
                readTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            }
        }
    }
    private val media = control.config { followRedirects = true }

    /** Fails with NOT_FOUND when another device, or none with files to browse, answers at [location]. */
    fun describe(location: HttpUrl, udn: String): ContentDirectory = call {
        val body = control.prepareGet(location.toString()).read(MAX_DESCRIPTION) { it == HttpStatusCode.OK }
        DeviceDescription.parse(body, location, udn) ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)
    }

    fun browse(directory: ContentDirectory, objectId: String, start: Int, count: Int): BrowsePage = call {
        val body = control.preparePost(directory.controlUrl.toString()) {
            header("SOAPACTION", "\"${directory.serviceType}#Browse\"")
            val request = BrowseMessages.request(directory.serviceType, objectId, start, count)
            setBody(TextContent(request, ContentType.Text.Xml.withCharset(Charsets.UTF_8)))
        }.read(MAX_LISTING) { it == HttpStatusCode.OK || it == HttpStatusCode.InternalServerError } // a SOAP fault
        BrowseMessages.parse(body)
    }

    fun open(url: HttpUrl, position: Long): RemoteMediaStream = call {
        streams.open(position) { serve ->
            media.prepareGet(url.toString()) { readFrom(position) }.execute { serve(it) }
        }
    }

    fun close() {
        streams.close()
        media.close()
        control.close()
    }

    /** Servers refuse any range of a stream they convert on the fly, even one from the start. */
    private fun HttpRequestBuilder.readFrom(position: Long) {
        if (position > 0) header(HttpHeaders.Range, "bytes=$position-")
        header(HttpHeaders.AcceptEncoding, "identity")
        header("transferMode.dlna.org", "Streaming")
    }

    private suspend fun HttpStatement.read(limit: Long, accept: (HttpStatusCode) -> Boolean): ByteArray =
        execute { response ->
            if (!accept(response.status)) throw response.status.toFailure()
            response.readAtMost(limit)
        }

    private suspend fun HttpResponse.readAtMost(limit: Long): ByteArray {
        val body = bodyAsChannel().readBuffer(limit + 1).readByteArray()
        if (body.size > limit) throw RemoteMediaException(RemoteFailure.PROTOCOL)
        return body
    }

    private fun <T> call(block: suspend () -> T): T = remoteCall { runBlocking { block() } }

    private companion object {
        /** Shorter than elsewhere: these servers are at home, and a changed address is usual. */
        const val CONNECT_MS = 4_000L
        const val MAX_DESCRIPTION = 1024L * 1024
        const val MAX_LISTING = 16L * 1024 * 1024
    }
}

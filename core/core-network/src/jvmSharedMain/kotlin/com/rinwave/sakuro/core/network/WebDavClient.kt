package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.PercentEncoding
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.engine.okhttp.OkHttpConfig
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BasicAuthCredentials
import io.ktor.client.plugins.auth.providers.DigestAuthCredentials
import io.ktor.client.plugins.auth.providers.basic
import io.ktor.client.plugins.auth.providers.digest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.content.TextContent
import io.ktor.http.contentLength
import io.ktor.http.takeFrom
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.discardExact
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

/** WebDAV over HTTP(S): PROPFIND for folders, ranged GET for files. */
internal class WebDavClient(private val server: NetworkServer, private val password: String) : ProtocolClient {

    private val trust = ServerTrust(server.trustedCertificate, systemHostnameVerifier())
    private val streams = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Basic sends the password as is, so it goes out unasked only after this server asked for it once. */
    @Volatile
    private var basicAccepted = false

    private val client = httpClient {
        if (server.username.isNotEmpty()) {
            val user = server.username
            val secret = password
            install(Auth) {
                listOf("SHA-256", "MD5").forEach { algorithm ->
                    digest {
                        algorithmName = algorithm
                        credentials { DigestAuthCredentials(user, secret) }
                    }
                }
                basic {
                    credentials { BasicAuthCredentials(user, secret) }
                    sendWithoutRequest { basicAccepted }
                }
            }
        }
    }

    /** For storage gateways that redirect downloads to another host, which must not see the credentials. */
    private val anonymousClient = lazy { httpClient {} }

    private val origin: Url = URLBuilder().apply {
        protocol = if (server.secure) URLProtocol.HTTPS else URLProtocol.HTTP
        host = if (':' in server.host) "[${server.host}]" else server.host
        port = server.effectivePort
    }.build()

    override fun list(path: String): List<NetworkEntry> = call {
        val folder = path.trimEnd('/') + "/"
        val body = request(folder, { response ->
            when (response.status) {
                HttpStatusCode.MultiStatus -> response.bodyAsBytes()
                // An ordinary web server answers PROPFIND with a page or "method not allowed".
                HttpStatusCode.OK, HttpStatusCode.MethodNotAllowed, HttpStatusCode.NotImplemented ->
                    throw RemoteMediaException(RemoteFailure.PROTOCOL)
                else -> throw failure(response.status)
            }
        }) {
            method = PROPFIND
            header("Depth", "1")
            setBody(TextContent(PROPFIND_BODY, ContentType.Application.Xml))
        }
        MultiStatusParser.parse(body, folder)
    }

    override fun open(path: String, position: Long): RemoteMediaStream = call {
        val opened = CompletableDeferred<HttpStream>()
        // The response lives inside `execute`, so a coroutine keeps it open until the stream is closed.
        val job = streams.launch {
            try {
                request(path, { response -> serve(response, position, opened) }) {
                    method = HttpMethod.Get
                    header(HttpHeaders.Range, "bytes=$position-")
                    // Transparent compression would shift byte positions.
                    header(HttpHeaders.AcceptEncoding, "identity")
                }
            } catch (@Suppress("TooGenericExceptionCaught") error: Throwable) {
                opened.completeExceptionally(error)
            }
        }
        try {
            opened.await().also { it.job = job }
        } catch (@Suppress("TooGenericExceptionCaught") error: Throwable) {
            job.cancel()
            throw error
        }
    }

    private suspend fun serve(response: HttpResponse, position: Long, opened: CompletableDeferred<HttpStream>) {
        val body: ByteReadChannel
        val total: Long
        when (response.status) {
            HttpStatusCode.PartialContent -> {
                body = response.bodyAsChannel()
                total = response.headers[HttpHeaders.ContentRange]?.substringAfterLast('/')?.toLongOrNull()
                    ?: response.contentLength()?.plus(position) ?: RemoteMediaStream.UNKNOWN_SIZE
            }
            // The server ignores ranges: read up to the position. Slow far into a file, but it plays.
            HttpStatusCode.OK -> {
                total = response.contentLength() ?: RemoteMediaStream.UNKNOWN_SIZE
                if (total in 0 until position) throw RemoteMediaException(RemoteFailure.OUT_OF_RANGE)
                body = response.bodyAsChannel().apply { discardExact(position) }
            }
            else -> throw failure(response.status)
        }
        opened.complete(HttpStream(body, total))
        awaitCancellation()
    }

    override fun close() {
        streams.cancel()
        client.close()
        if (anonymousClient.isInitialized()) anonymousClient.value.close()
    }

    /** Follows redirects by hand: credentials stay with the host the user entered them for. */
    private suspend fun <T> request(
        path: String,
        handle: suspend (HttpResponse) -> T,
        configure: HttpRequestBuilder.() -> Unit,
    ): T {
        var target = Url(origin.toString().trimEnd('/') + PercentEncoding.encodePath(path))
        repeat(MAX_REDIRECTS) {
            val http = if (target.isSameServer()) client else anonymousClient.value
            val requested = target
            val statement = http.prepareRequest {
                url.takeFrom(requested)
                configure()
            }
            var result: Result<T>? = null
            statement.execute { response ->
                val location = response.headers[HttpHeaders.Location]
                if (response.status.value in REDIRECTS && location != null) {
                    target = URLBuilder(requested).takeFrom(location).build()
                } else {
                    if (response.request.headers[HttpHeaders.Authorization]?.startsWith("Basic") == true) {
                        basicAccepted = response.status != HttpStatusCode.Unauthorized
                    }
                    result = Result.success(handle(response))
                }
            }
            result?.let { return it.getOrThrow() }
        }
        throw RemoteMediaException(RemoteFailure.PROTOCOL)
    }

    private fun Url.isSameServer() = protocol == origin.protocol && host == origin.host && port == origin.port

    private fun <T> call(block: suspend CoroutineScope.() -> T): T =
        trust.explain { remoteCall { runBlocking(block = block) } }

    private fun failure(status: HttpStatusCode) = RemoteMediaException(
        when (status) {
            HttpStatusCode.Unauthorized -> RemoteFailure.AUTHENTICATION
            HttpStatusCode.Forbidden -> RemoteFailure.ACCESS_DENIED
            HttpStatusCode.NotFound, HttpStatusCode.Gone -> RemoteFailure.NOT_FOUND
            HttpStatusCode.RequestedRangeNotSatisfiable -> RemoteFailure.OUT_OF_RANGE
            else -> if (status.value >= SERVER_ERROR) RemoteFailure.UNREACHABLE else RemoteFailure.PROTOCOL
        },
    )

    private fun httpClient(extra: HttpClientConfig<OkHttpConfig>.() -> Unit) = HttpClient(OkHttp) {
        followRedirects = false
        expectSuccess = false
        install(UserAgent) { agent = "Sakuro" }
        engine {
            config {
                followRedirects(false)
                followSslRedirects(false)
                connectTimeout(CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                readTimeout(READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                sslSocketFactory(trust.sslContext.socketFactory, trust.trustManager)
                hostnameVerifier(trust.hostnameVerifier)
            }
        }
        extra()
    }

    private class HttpStream(
        private val channel: ByteReadChannel,
        override val totalBytes: Long,
    ) : RemoteMediaStream {
        lateinit var job: Job

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = remoteCall {
            if (length == 0) 0 else runBlocking { channel.readAvailable(buffer, offset, length) }
        }

        override fun close() = job.cancel()
    }

    private companion object {
        val PROPFIND = HttpMethod("PROPFIND")
        const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop>""" +
            "<d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"
        const val MAX_REDIRECTS = 5
        const val SERVER_ERROR = 500
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}

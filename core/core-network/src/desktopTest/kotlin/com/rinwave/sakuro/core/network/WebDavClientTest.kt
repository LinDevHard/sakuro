package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.PercentEncoding
import com.rinwave.sakuro.core.model.RemoteFailure
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebDavClientTest {

    private val executor = Executors.newCachedThreadPool()
    private val servers = mutableListOf<HttpServer>()
    private val clients = mutableListOf<WebDavClient>()
    private val seenAuthorization = mutableListOf<String?>()

    @AfterTest
    fun stop() {
        clients.forEach { it.close() }
        servers.forEach { it.stop(0) }
        executor.shutdownNow()
    }

    private fun serve(server: HttpServer = httpServer(), handler: (HttpExchange) -> Unit): NetworkServer {
        server.executor = executor
        server.createContext("/") { exchange ->
            synchronized(seenAuthorization) {
                seenAuthorization += exchange.requestHeaders.getFirst("Authorization")
            }
            exchange.use(handler)
        }
        server.start()
        servers += server
        return NetworkServer(
            "id", "dav", NetworkProtocol.WEBDAV, "127.0.0.1", server.address.port,
            username = "Mufasa", secure = server is HttpsServer,
        )
    }

    private fun httpServer() = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

    private fun client(server: NetworkServer, password: String = "Circle of Life") =
        WebDavClient(server, password).also { clients += it }

    private fun HttpExchange.answer(
        status: Int,
        body: ByteArray = ByteArray(0),
        headers: Map<String, String> = emptyMap(),
    ) {
        requestBody.readBytes()
        headers.forEach { (name, value) -> responseHeaders.add(name, value) }
        sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) runCatching { responseBody.write(body) }
    }

    private fun HttpExchange.serveFile() {
        val start = requestHeaders.getFirst("Range").removePrefix("bytes=").removeSuffix("-").toInt()
        if (start >= CONTENT.size) return answer(416)
        val range = "bytes $start-${CONTENT.size - 1}/${CONTENT.size}"
        answer(206, CONTENT.copyOfRange(start, CONTENT.size), mapOf("Content-Range" to range))
    }

    private val listing = """<?xml version="1.0"?>
        <D:multistatus xmlns:D="DAV:"><D:response><D:href>/dav/My%20Films/</D:href><D:propstat><D:prop>
        <D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>
        <D:response><D:href>/dav/My%20Films/%D0%A4%D0%B8%D0%BB%D1%8C%D0%BC%20a+b.mkv</D:href><D:propstat><D:prop>
        <D:resourcetype/><D:getcontentlength>123456789012</D:getcontentlength>
        <D:getlastmodified>Tue, 01 Dec 2026 10:00:00 GMT</D:getlastmodified></D:prop></D:propstat></D:response>
        <D:response><D:href>http://other-name/dav/My%20Films/Season%201/</D:href><D:propstat><D:prop>
        <D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat></D:response>
        <D:response><D:href>/dav/My%20Films/.hidden</D:href></D:response></D:multistatus>""".encodeToByteArray()

    @Test
    fun listsAFolder() {
        val server = serve { exchange ->
            assertEquals("PROPFIND", exchange.requestMethod)
            assertEquals("1", exchange.requestHeaders.getFirst("Depth"))
            assertEquals("/dav/My%20Films/", exchange.requestURI.rawPath)
            exchange.answer(207, listing)
        }
        val entries = client(server).list("/dav/My Films")
        assertEquals(
            listOf(
                NetworkEntry("Фильм a+b.mkv", "/dav/My Films/Фильм a+b.mkv", false, 123456789012, 1796119200000),
                NetworkEntry("Season 1", "/dav/My Films/Season 1", true),
            ),
            entries,
        )
    }

    @Test
    fun readsFromAnyPosition() {
        val client = client(serve { it.serveFile() })
        assertContentEquals(CONTENT, client.open("/a b.mkv", 0).readAllAndClose())
        val middle = client.open("/a b.mkv", 200_001)
        assertEquals(CONTENT.size.toLong(), middle.totalBytes)
        assertContentEquals(CONTENT.copyOfRange(200_001, CONTENT.size), middle.readAllAndClose())
        assertFailure(RemoteFailure.OUT_OF_RANGE) { client.open("/a b.mkv", CONTENT.size + 1L) }
    }

    @Test
    fun skipsAheadWhenTheServerIgnoresRanges() {
        val stream = client(serve { it.answer(200, CONTENT) }).open("/a.mkv", 1_000)
        assertEquals(CONTENT.size.toLong(), stream.totalBytes)
        assertContentEquals(CONTENT.copyOfRange(1_000, CONTENT.size), stream.readAllAndClose())
    }

    @Test
    fun closingEarlyDoesNotBreakLaterReads() {
        val client = client(serve { it.serveFile() })
        repeat(20) {
            client.open("/a.mkv", 0).apply { read(ByteArray(10), 0, 10) }.close()
        }
        assertContentEquals(CONTENT, client.open("/a.mkv", 0).readAllAndClose())
    }

    @Test
    fun sendsBasicCredentialsOnlyAfterTheServerAskedForThem() {
        val expected = "Basic " + Base64.getEncoder().encodeToString("Mufasa:Circle of Life".encodeToByteArray())
        val client = client(
            serve { exchange ->
                if (exchange.requestHeaders.getFirst("Authorization") == expected) {
                    exchange.serveFile()
                } else {
                    exchange.answer(401, headers = mapOf("WWW-Authenticate" to "Basic realm=\"dav\""))
                }
            },
        )
        repeat(2) { client.open("/a.mkv", 0).readAllAndClose() }
        assertEquals(listOf(null, expected, expected), seenAuthorization)
    }

    @Test
    fun signsDigestChallengesAndNeverFallsBackToBasic() {
        listOf("MD5", "SHA-256").forEach { algorithm ->
            seenAuthorization.clear()
            val challenge = "Digest realm=\"dav\", qop=\"auth\", algorithm=$algorithm, nonce=\"n1\", opaque=\"o\""
            val client = client(
                serve { exchange ->
                    val header = exchange.requestHeaders.getFirst("Authorization")
                    if (header != null && isValidDigest(header, exchange, algorithm)) {
                        exchange.serveFile()
                    } else {
                        exchange.answer(401, headers = mapOf("WWW-Authenticate" to challenge))
                    }
                },
            )
            assertContentEquals(CONTENT, client.open("/a b.mkv", 0).readAllAndClose(), algorithm)
            assertTrue(seenAuthorization.none { it?.startsWith("Basic") == true })
        }
    }

    private fun isValidDigest(header: String, exchange: HttpExchange, algorithm: String): Boolean {
        fun hash(text: String) = MessageDigest.getInstance(algorithm).digest(text.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        val fields = Regex("(\\w+)=(?:\"([^\"]*)\"|([^, ]+))").findAll(header)
            .associate { it.groupValues[1] to it.groupValues[2].ifEmpty { it.groupValues[3] } }
        val secret = hash("Mufasa:dav:Circle of Life")
        val request = hash("${exchange.requestMethod}:${exchange.requestURI.rawPath}")
        val expected = hash("$secret:n1:${fields["nc"]}:${fields["cnonce"]}:auth:$request")
        return fields["response"] == expected
    }

    @Test
    fun followsRedirectsWithoutLeakingCredentials() {
        val cdn = serve { it.serveFile() }
        val basic = "Basic realm=\"dav\""
        val server = serve { exchange ->
            if (exchange.requestHeaders.getFirst("Authorization") == null) {
                exchange.answer(401, headers = mapOf("WWW-Authenticate" to basic))
            } else {
                exchange.answer(302, headers = mapOf("Location" to "http://127.0.0.1:${cdn.port}/signed?x=1"))
            }
        }
        assertContentEquals(CONTENT, client(server).open("/a.mkv", 0).readAllAndClose())
        assertNull(seenAuthorization.last())
    }

    @Test
    fun explainsFailures() {
        mapOf(
            401 to RemoteFailure.AUTHENTICATION,
            403 to RemoteFailure.ACCESS_DENIED,
            404 to RemoteFailure.NOT_FOUND,
            405 to RemoteFailure.PROTOCOL,
            200 to RemoteFailure.PROTOCOL,
            503 to RemoteFailure.UNREACHABLE,
        ).forEach { (status, failure) ->
            assertFailure(failure) { client(serve { it.answer(status) }).list("/") }
        }
        val broken = serve { it.answer(207, "<html>".encodeToByteArray()) }
        assertFailure(RemoteFailure.PROTOCOL) { client(broken).list("/") }
        // A bare socket: the JDK server may wait for a line end that a TLS greeting need not contain.
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { plain ->
            thread {
                plain.accept().use {
                    it.getInputStream().read()
                    it.getOutputStream().write("HTTP/1.1 400 Bad Request\r\n\r\n".encodeToByteArray())
                }
            }
            val server = NetworkServer("x", "", NetworkProtocol.WEBDAV, "127.0.0.1", plain.localPort, secure = true)
            assertFailure(RemoteFailure.PROTOCOL) { client(server).list("/") }
        }
        val closed = ServerSocket(0).use { it.localPort }
        val nobody = NetworkServer("x", "", NetworkProtocol.WEBDAV, "127.0.0.1", closed)
        assertFailure(RemoteFailure.UNREACHABLE) { client(nobody).list("/") }
    }

    @Test
    fun trustsASelfSignedCertificateOnlyOnceItIsPinned() {
        val certificate = HeldCertificate.Builder().commonName("my-nas").build()
        val tls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        val https = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            .apply { httpsConfigurator = HttpsConfigurator(tls.sslContext()) }
        val server = serve(https) { it.answer(207, listing) }

        val error = assertFailure(RemoteFailure.CERTIFICATE) { client(server).list("/dav/My Films") }
        val offered = assertNotNull(error.certificate)
        assertTrue("my-nas" in offered.subject)

        assertFailure(RemoteFailure.CERTIFICATE) {
            client(server.copy(trustedCertificate = "00".repeat(32))).list("/dav/My Films")
        }
        assertEquals(2, client(server.copy(trustedCertificate = offered.sha256)).list("/dav/My Films").size)
    }

    @Test
    fun ignoresExternalEntities() {
        val body = """<?xml version="1.0"?><!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/hosts">]>
            <D:multistatus xmlns:D="DAV:"><D:response><D:href>/v&e;.mkv</D:href></D:response></D:multistatus>"""
        assertEquals(listOf("v.mkv"), MultiStatusParser.parse(body.encodeToByteArray(), "/").map { it.name })
        assertEquals("%2B", PercentEncoding.encodeSegment("+"))
    }
}

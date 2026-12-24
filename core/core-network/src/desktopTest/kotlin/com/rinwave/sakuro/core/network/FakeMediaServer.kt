package com.rinwave.sakuro.core.network

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import java.nio.channels.DatagramChannel
import java.util.concurrent.Executors
import kotlin.concurrent.thread

private val loopback = InetAddress.getLoopbackAddress()

/** The multicast group of a test: every query sent to it is answered with the current [replies]. */
internal class FakeNetwork : AutoCloseable {
    private val socket = DatagramSocket(InetSocketAddress(loopback, 0))

    @Volatile
    var replies: List<String> = emptyList()

    val queries: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    var locksHeld = 0
        private set

    init {
        thread(isDaemon = true) {
            val packet = DatagramPacket(ByteArray(2_048), 2_048)
            try {
                while (true) {
                    packet.length = 2_048
                    socket.receive(packet)
                    queries += String(packet.data, 0, packet.length)
                    replies.map { it.encodeToByteArray() }
                        .forEach { socket.send(DatagramPacket(it, it.size, packet.socketAddress)) }
                }
            } catch (_: SocketException) {
                return@thread
            }
        }
    }

    fun client(windowMs: Long = 600) = SsdpClient(
        multicast = {
            locksHeld++
            AutoCloseable { locksHeld-- }
        },
        group = socket.localSocketAddress as InetSocketAddress,
        windowMs = windowMs,
        channels = { listOf(DatagramChannel.open().bind(InetSocketAddress(loopback, 0))) },
    )

    override fun close() = socket.close()
}

/** A UPnP media server: a description, a ContentDirectory and one media file. */
internal class FakeMediaServer(
    val udn: String = "uuid:living-room",
    private val name: String = "Living Room",
) : AutoCloseable {
    /** DIDL-Lite elements by the ID of the folder that holds them. */
    val children = mutableMapOf<String, List<String>>()
    val browsed: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    val ranges: MutableList<String?> = java.util.Collections.synchronizedList(mutableListOf())
    var controlUrl = "/control?a=1&amp;b=2"
    var reportTotal = true
    var ignoreStart = false

    private val executor = Executors.newCachedThreadPool()
    private val http = HttpServer.create(InetSocketAddress(loopback, 0), 0).also {
        it.executor = executor
        it.createContext("/desc.xml") { exchange -> exchange.answer(200, description()) }
        it.createContext("/control", ::control)
        it.createContext("/media", ::media)
        it.start()
    }
    val port: Int = http.address.port
    val location = "http://127.0.0.1:$port/desc.xml"
    val saved = NetworkServer(
        "id", "", NetworkProtocol.DLNA, "127.0.0.1", port, device = UpnpDevice(udn, "/desc.xml"),
    )

    fun ssdpReply(udn: String = this.udn, location: String = this.location) =
        "HTTP/1.1 200 OK\r\nCache-Control: max-age=1800\r\nLocation: $location\r\n" +
            "ST: ${SsdpClient.MEDIA_SERVER}\r\nUSN: $udn::${SsdpClient.MEDIA_SERVER}\r\n\r\n"

    override fun close() {
        http.stop(0)
        executor.shutdownNow()
    }

    /** An embedded device next to the media server, and a second service with a control URL of its own. */
    private fun description() = """<?xml version="1.0"?>
        <root xmlns="urn:schemas-upnp-org:device-1-0"><device><friendlyName>Router</friendlyName>
        <UDN>uuid:router</UDN><deviceList><device><friendlyName>$name</friendlyName><UDN>$udn</UDN><serviceList>
        <service><serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType>
        <controlURL>/wrong</controlURL></service>
        <service><serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
        <controlURL>$controlUrl</controlURL></service></serviceList></device></deviceList></device></root>"""

    private fun control(exchange: HttpExchange) {
        val request = exchange.requestBody.readBytes().decodeToString()
        fun argument(name: String) = request.substringAfter("<$name>").substringBefore("</$name>")
        check(exchange.requestHeaders.getFirst("SOAPACTION") == ACTION) { "wrong action" }
        check(exchange.requestURI.rawQuery == "a=1&b=2") { "wrong control URL" }
        val id = argument("ObjectID")
        browsed += id
        val all = children[id] ?: return exchange.answer(500, FAULT)
        val start = if (ignoreStart) 0 else argument("StartingIndex").toInt()
        val page = all.drop(start).take(minOf(argument("RequestedCount").toInt(), MAX_PAGE))
        val didl = "<DIDL-Lite>${page.joinToString("")}</DIDL-Lite>"
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        exchange.answer(
            200,
            """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
            <u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>$didl</Result>
            <NumberReturned>${page.size}</NumberReturned><TotalMatches>${if (reportTotal) all.size else 0}</TotalMatches>
            </u:BrowseResponse></s:Body></s:Envelope>""",
        )
    }

    private fun media(exchange: HttpExchange) {
        if (exchange.requestURI.path != "/media/original.mkv") return exchange.answer(404, "")
        val range = exchange.requestHeaders.getFirst("Range")
        ranges += range
        val start = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
        if (range != null) {
            exchange.responseHeaders.add("Content-Range", "bytes $start-${CONTENT.size - 1}/${CONTENT.size}")
        }
        exchange.sendResponseHeaders(if (range == null) 200 else 206, (CONTENT.size - start).toLong())
        runCatching { exchange.responseBody.write(CONTENT, start, CONTENT.size - start) }
        exchange.close()
    }

    private fun HttpExchange.answer(status: Int, body: String) {
        val bytes = body.encodeToByteArray()
        sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) responseBody.write(bytes)
        close()
    }

    companion object {
        private const val ACTION = "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\""

        /** Smaller than what the client asks for, as real servers do. */
        private const val MAX_PAGE = 50
        private const val FAULT = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
            <s:Fault><faultcode>s:Client</faultcode><detail><UPnPError xmlns="urn:schemas-upnp-org:control-1-0">
            <errorCode>701</errorCode></UPnPError></detail></s:Fault></s:Body></s:Envelope>"""

        fun folder(id: String, title: String) =
            """<container id="$id" parentID="0" restricted="1"><dc:title>$title</dc:title></container>"""

        fun video(id: String, title: String, extra: String = "", resources: String = original()) =
            """<item id="$id"><dc:title>$title</dc:title>$extra$resources</item>"""

        fun original(url: String = "/media/original.mkv", type: String = "video/x-matroska", flags: String = "*") =
            """<res protocolInfo="http-get:*:$type:$flags" size="123" duration="1:02:03.500">$url</res>"""
    }
}

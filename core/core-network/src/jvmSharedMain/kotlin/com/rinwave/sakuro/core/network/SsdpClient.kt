package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.LocalHosts
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.StandardProtocolFamily
import java.net.StandardSocketOptions
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.concurrent.TimeUnit

/** Keeps the Wi-Fi hardware from dropping multicast traffic until the returned handle is closed. */
fun interface MulticastGuard {
    fun hold(): AutoCloseable

    companion object {
        val None: MulticastGuard = MulticastGuard { AutoCloseable {} }
    }
}

/** A device's answer to a search. */
internal data class SsdpReply(val udn: String, val location: HttpUrl)

/** Searches the local network for UPnP devices (SSDP `M-SEARCH`, IPv4). */
internal class SsdpClient(
    private val multicast: MulticastGuard = MulticastGuard.None,
    private val group: InetSocketAddress = InetSocketAddress(InetAddress.getByAddress(GROUP), PORT),
    private val windowMs: Long = WINDOW_MS,
    private val channels: () -> List<DatagramChannel> = ::lanChannels,
) {
    /**
     * Blocks for the length of the search, or until [onReply] returns false. Every device may
     * answer several times. Interrupting the thread ends the search with [InterruptedException].
     */
    @Throws(IOException::class, InterruptedException::class)
    fun search(targets: List<String>, onReply: (SsdpReply) -> Boolean) {
        multicast.hold().use {
            val open = channels()
            try {
                exchange(open, targets.map(::request), onReply)
            } finally {
                open.forEach { runCatching { it.close() } }
            }
        }
    }

    private fun exchange(open: List<DatagramChannel>, requests: List<ByteArray>, onReply: (SsdpReply) -> Boolean) =
        Selector.open().use { selector ->
            open.forEach {
                it.configureBlocking(false)
                it.register(selector, SelectionKey.OP_READ)
            }
            askAndListen(selector, open, requests, onReply)
        }

    private fun askAndListen(
        selector: Selector,
        open: List<DatagramChannel>,
        requests: List<ByteArray>,
        onReply: (SsdpReply) -> Boolean,
    ) {
        val start = System.nanoTime()
        fun elapsedMs() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        val buffer = ByteBuffer.allocate(MAX_DATAGRAM)
        var sent = 0
        while (elapsedMs() < windowMs) {
            // UDP gets lost, so the question is asked more than once.
            if (sent < SENDS && elapsedMs() >= sent * RESEND_MS) {
                sendAll(open, requests)
                sent++
            }
            val next = if (sent < SENDS) minOf(sent * RESEND_MS, windowMs) else windowMs
            selector.select((next - elapsedMs()).coerceAtLeast(1))
            if (Thread.interrupted()) throw InterruptedException()
            selector.selectedKeys().clear()
            if (!open.all { receive(it, buffer, onReply) }) return
        }
    }

    private fun sendAll(open: List<DatagramChannel>, requests: List<ByteArray>) =
        open.forEach { channel -> requests.forEach { send(channel, it) } }

    /** One interface without a route must not end the search on the others. */
    private fun send(channel: DatagramChannel, request: ByteArray) {
        try {
            channel.send(ByteBuffer.wrap(request), group)
        } catch (_: IOException) {
            return
        }
    }

    /** False once [onReply] has what it was looking for. */
    private fun receive(channel: DatagramChannel, buffer: ByteBuffer, onReply: (SsdpReply) -> Boolean): Boolean {
        while (channel.isOpen) {
            buffer.clear()
            val sender = channel.receive(buffer) as? InetSocketAddress ?: return true
            val text = String(buffer.array(), 0, buffer.position(), Charsets.UTF_8)
            val reply = parse(text, sender.address)
            if (reply != null && !onReply(reply)) return false
        }
        return true
    }

    private fun request(target: String): ByteArray = listOf(
        "M-SEARCH * HTTP/1.1",
        "HOST: 239.255.255.250:1900",
        "MAN: \"ssdp:discover\"",
        "MX: $MAX_REPLY_DELAY_SECONDS",
        "ST: $target",
        "",
        "",
    ).joinToString("\r\n").encodeToByteArray()

    companion object {
        const val MEDIA_SERVER = "urn:schemas-upnp-org:device:MediaServer:1"

        private val GROUP = byteArrayOf(239.toByte(), 255.toByte(), 255.toByte(), 250.toByte())
        private const val PORT = 1900
        private const val MAX_REPLY_DELAY_SECONDS = 2
        private const val WINDOW_MS = 3_000L
        private const val RESEND_MS = 400L
        private const val SENDS = 2
        private const val MAX_DATAGRAM = 8 * 1024

        /** Null unless the reply points back at the device in the local network that sent it. */
        fun parse(text: String, sender: InetAddress): SsdpReply? {
            val lines = text.lines()
            if (!lines.first().startsWith("HTTP/1.1 200")) return null
            val headers = lines.drop(1).associate {
                it.substringBefore(':').trim().uppercase() to it.substringAfter(':', "").trim()
            }
            val udn = headers["USN"]?.substringBefore("::")?.takeIf { it.startsWith("uuid:") } ?: return null
            val location = headers["LOCATION"]?.toHttpUrlOrNull() ?: return null
            val address = sender.hostAddress
            val isLocal = sender.isLoopbackAddress || LocalHosts.matches(address)
            return SsdpReply(udn, location).takeIf { isLocal && !location.isHttps && location.host == address }
        }
    }
}

/** One socket per network, since the default route may lead to mobile data or a VPN. */
private fun lanChannels(): List<DatagramChannel> =
    NetworkInterface.getNetworkInterfaces()?.asSequence().orEmpty()
        .filter { runCatching { it.isUp && it.supportsMulticast() && !it.isPointToPoint }.getOrDefault(false) }
        .filterNot { it.isLoopback }
        .mapNotNull { network ->
            val address = network.inetAddresses.asSequence().firstOrNull { it is Inet4Address }
            address?.let { runCatching { lanChannel(network, it) }.getOrNull() }
        }
        .toList()

private fun lanChannel(network: NetworkInterface, address: InetAddress): DatagramChannel {
    val channel = DatagramChannel.open(StandardProtocolFamily.INET)
    return try {
        channel.bind(InetSocketAddress(address, 0))
            .setOption(StandardSocketOptions.IP_MULTICAST_IF, network)
            .setOption(StandardSocketOptions.IP_MULTICAST_TTL, 2)
    } catch (error: IOException) {
        channel.close()
        throw error
    }
}

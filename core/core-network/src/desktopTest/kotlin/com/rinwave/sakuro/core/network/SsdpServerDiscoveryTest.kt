package com.rinwave.sakuro.core.network

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SsdpServerDiscoveryTest {

    private val network = FakeNetwork()
    private val plex = FakeMediaServer("uuid:plex", "Plex")
    private val jellyfin = FakeMediaServer("uuid:jellyfin", "Jellyfin")

    @AfterTest
    fun stop() = listOf(network, plex, jellyfin).forEach { it.close() }

    @Test
    fun findsServersAndForgetsThoseThatLeave() = runBlocking {
        network.replies = listOf(plex.ssdpReply(), "garbage", jellyfin.ssdpReply(), jellyfin.ssdpReply("uuid:nobody"))
        val updates = SsdpServerDiscovery(network.client(windowMs = 200), pauseMs = 50).servers()
        withTimeout(20_000) {
            var both: List<DiscoveredServer>? = null
            updates.first { found ->
                if (found.size == 2) {
                    both = found
                    network.replies = listOf(plex.ssdpReply())
                }
                both != null && found.size == 1
            }
            assertEquals(
                listOf("Jellyfin" to jellyfin.port, "Plex" to plex.port),
                both?.map { it.name to it.port },
            )
            assertEquals(UpnpDevice("uuid:jellyfin", "/desc.xml"), both?.first()?.device)
        }
        assertTrue(network.queries.first().startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue(network.queries.first().endsWith("\r\n\r\n"))
        assertEquals(0, network.locksHeld)
    }

    @Test
    fun believesOnlyRepliesAboutTheSenderItself() {
        val sender = InetAddress.getByName("192.168.1.5")
        fun reply(location: String) = plex.ssdpReply(location = location)
        assertNotNull(SsdpClient.parse(reply("http://192.168.1.5:8200/rootDesc.xml"), sender))
        assertNull(SsdpClient.parse(reply("http://192.168.1.1/admin"), sender))
        assertNull(SsdpClient.parse(reply("https://192.168.1.5/"), sender))
        assertNull(SsdpClient.parse(reply("file:///etc/hosts"), sender))
        assertNull(SsdpClient.parse(reply("http://203.0.113.9/"), InetAddress.getByName("203.0.113.9")))
        assertNull(SsdpClient.parse("NOTIFY * HTTP/1.1\r\n\r\n", sender))
        assertNull(SsdpClient.parse("", sender))
    }
}

package com.rinwave.sakuro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerAddressTest {

    @Test
    fun readsPlainHosts() {
        assertEquals(ServerAddress("nas.local"), ServerAddress.parse(" nas.local "))
        assertEquals(ServerAddress("192.168.1.5", port = 2121), ServerAddress.parse("192.168.1.5:2121"))
        assertEquals(ServerAddress("nas", path = "/Movies"), ServerAddress.parse("nas/Movies/"))
    }

    @Test
    fun readsPastedLinks() {
        assertEquals(
            ServerAddress("nas", NetworkProtocol.SMB, path = "/My Movies", secure = false),
            ServerAddress.parse("smb://nas/My%20Movies"),
        )
        assertEquals(
            ServerAddress("nas", NetworkProtocol.SMB, path = "/Movies/Anime", secure = false),
            ServerAddress.parse("\\\\nas\\Movies\\Anime"),
        )
        assertEquals(
            ServerAddress(
                "cloud.example.com", NetworkProtocol.WEBDAV, 8443, "/remote.php/dav", username = "me", secure = true,
            ),
            ServerAddress.parse("https://me:secret@cloud.example.com:8443/remote.php/dav/"),
        )
    }

    @Test
    fun readsIpv6() {
        assertEquals(
            ServerAddress("fd00::5", NetworkProtocol.FTP, 2121, secure = false),
            ServerAddress.parse("ftp://[fd00::5]:2121"),
        )
        assertEquals(ServerAddress("fd00::5"), ServerAddress.parse("fd00::5"))
    }

    @Test
    fun rejectsWhatIsNotAnAddress() {
        listOf("", "  ", "sftp://nas", "my nas", "nas:0", "nas:99999", "nas:abc", "smb://", "/Movies")
            .forEach { assertNull(ServerAddress.parse(it), it) }
    }
}

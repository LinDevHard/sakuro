package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Runs against a real server only when `SAKURO_SMB_TEST=host:port:user:password` is set: there is
 * no embeddable SMB server to rely on in CI. The server must share `Media` with a folder that
 * contains at least one video directly inside `Media/My Films`.
 */
class SmbClientTest {

    private val target = System.getenv("SAKURO_SMB_TEST")?.split(':')?.let { parts ->
        NetworkServer("id", "", NetworkProtocol.SMB, parts[0], parts[1].toInt(), username = parts[2]) to parts[3]
    }

    @Test
    fun listsSharesFoldersAndReadsFiles() {
        val (server, password) = target ?: return
        val client = SmbClient(server, password)
        assertTrue(client.list("/").any { it.name.equals("Media", ignoreCase = true) && it.isDirectory })
        val video = client.list("/Media/My Films").first { it.isVideo }
        assertTrue(video.sizeBytes > 0)

        val whole = client.open(video.path, 0).readAllAndClose()
        assertEquals(video.sizeBytes, whole.size.toLong())
        val position = whole.size / 2 + 1
        assertContentEquals(
            whole.copyOfRange(position, whole.size),
            client.open(video.path, position.toLong()).readAllAndClose(),
        )
        assertFailure(RemoteFailure.OUT_OF_RANGE) { client.open(video.path, whole.size + 1L) }
        assertFailure(RemoteFailure.NOT_FOUND) { client.open("/Media/nope.mkv", 0) }
        assertFailure(RemoteFailure.NOT_FOUND) { client.list("/NoSuchShare") }
        client.close()
    }

    @Test
    fun explainsFailures() {
        val (server, _) = target ?: return
        assertFailure(RemoteFailure.AUTHENTICATION) { SmbClient(server, "wrong").list("/") }
        assertFailure(RemoteFailure.UNREACHABLE) { SmbClient(server.copy(port = 1), "x").list("/") }
    }
}

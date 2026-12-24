package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import okhttp3.tls.HeldCertificate
import org.apache.ftpserver.FtpServer
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.ssl.SslConfigurationFactory
import org.apache.ftpserver.usermanager.impl.BaseUser
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import java.security.KeyStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FtpClientTest {

    private val root: File = Files.createTempDirectory("sakuro-ftp").toFile()
    private var ftp: FtpServer? = null

    @BeforeTest
    fun files() {
        File(root, "My Films/Season 1").mkdirs()
        File(root, "My Films/Фильм 1.mkv").writeBytes(CONTENT)
        File(root, "My Films/.hidden").writeText("x")
    }

    @AfterTest
    fun stop() {
        ftp?.stop()
        root.deleteRecursively()
    }

    private fun serve(certificate: HeldCertificate? = null): NetworkServer {
        val port = ServerSocket(0).use { it.localPort }
        val listener = ListenerFactory().apply {
            this.port = port
            serverAddress = "127.0.0.1"
            if (certificate != null) sslConfiguration = certificate.toSslConfiguration()
        }
        val factory = FtpServerFactory().apply { addListener("default", listener.createListener()) }
        factory.userManager.save(
            BaseUser().apply {
                name = "me"
                password = "secret"
                homeDirectory = root.path
            },
        )
        ftp = factory.createServer().apply { start() }
        return NetworkServer(
            "id", "", NetworkProtocol.FTP, "127.0.0.1", port, username = "me", secure = certificate != null,
        )
    }

    private fun HeldCertificate.toSslConfiguration() = SslConfigurationFactory().apply {
        val store = KeyStore.getInstance("PKCS12").apply { load(null, null) }
        store.setKeyEntry("ftp", keyPair.private, "changeit".toCharArray(), arrayOf(certificate))
        val file = File(root.parentFile, root.name + ".p12").apply { deleteOnExit() }
        file.outputStream().use { store.store(it, "changeit".toCharArray()) }
        keystoreFile = file
        keystoreType = "PKCS12"
        keystorePassword = "changeit"
        keyPassword = "changeit"
    }.createSslConfiguration()

    @Test
    fun listsAndReads() {
        val client = FtpClient(serve(), "secret")
        val entries = client.list("/My Films").sortedBy { it.name }
        assertEquals(listOf("Season 1", "Фильм 1.mkv"), entries.map { it.name })
        assertTrue(entries[0].isDirectory)
        assertEquals(CONTENT.size.toLong(), entries[1].sizeBytes)
        assertTrue(entries[1].modifiedEpochMs > 0)

        val path = entries[1].path
        assertContentEquals(CONTENT, client.open(path, 0).readAllAndClose())
        val middle = client.open(path, 123_456)
        assertEquals(CONTENT.size.toLong(), middle.totalBytes)
        assertContentEquals(CONTENT.copyOfRange(123_456, CONTENT.size), middle.readAllAndClose())
        client.open(path, 0).apply { read(ByteArray(10), 0, 10) }.close()
        assertFailure(RemoteFailure.OUT_OF_RANGE) { client.open(path, CONTENT.size + 1L) }
    }

    @Test
    fun explainsFailures() {
        val server = serve()
        assertFailure(RemoteFailure.AUTHENTICATION) { FtpClient(server, "wrong").list("/") }
        assertFailure(RemoteFailure.NOT_FOUND) { FtpClient(server, "secret").list("/nope") }
        assertFailure(RemoteFailure.NOT_FOUND) { FtpClient(server, "secret").open("/nope.mkv", 0) }
        ftp?.stop()
        assertFailure(RemoteFailure.UNREACHABLE) { FtpClient(server, "secret").list("/") }
    }

    @Test
    fun encryptsWithAPinnedCertificate() {
        val server = serve(HeldCertificate.Builder().commonName("my-nas").build())
        val error = assertFailure(RemoteFailure.CERTIFICATE) { FtpClient(server, "secret").list("/") }
        val pinned = server.copy(trustedCertificate = assertNotNull(error.certificate).sha256)
        val client = FtpClient(pinned, "secret")
        assertEquals(1, client.list("/").size)
        assertContentEquals(CONTENT, client.open("/My Films/Фильм 1.mkv", 0).readAllAndClose())
    }
}

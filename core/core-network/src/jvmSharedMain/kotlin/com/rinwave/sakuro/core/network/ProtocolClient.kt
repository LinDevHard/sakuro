package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteMediaStream

/**
 * One server's file system. Calls block and may come from several threads at once; failures
 * leave as [com.rinwave.sakuro.core.model.RemoteMediaException].
 */
internal interface ProtocolClient {
    fun list(path: String): List<NetworkEntry>

    fun open(path: String, position: Long): RemoteMediaStream

    /** Drops connections; open streams may fail afterwards. */
    fun close()
}

internal fun interface ProtocolClientFactory {
    /** [onMoved] receives the server with its new address, on any thread. */
    fun create(server: NetworkServer, password: String, onMoved: (NetworkServer) -> Unit): ProtocolClient
}

internal class DefaultProtocolClientFactory(private val ssdp: SsdpClient) : ProtocolClientFactory {
    override fun create(
        server: NetworkServer,
        password: String,
        onMoved: (NetworkServer) -> Unit,
    ): ProtocolClient = when (server.protocol) {
        NetworkProtocol.SMB -> SmbClient(server, password)
        NetworkProtocol.WEBDAV -> WebDavClient(server, password)
        NetworkProtocol.FTP -> FtpClient(server, password)
        NetworkProtocol.DLNA -> DlnaClient(server, ssdp, onMoved)
    }
}

internal const val CONNECT_TIMEOUT_MS = 8_000
internal const val READ_TIMEOUT_MS = 15_000

internal fun childPath(parent: String, name: String): String = parent.trimEnd('/') + "/" + name

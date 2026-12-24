package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The [NetworkRepository] of every JVM target: one live client per saved server. */
fun networkRepository(
    store: NetworkServerStore,
    vault: CredentialVault,
    multicast: MulticastGuard = MulticastGuard.None,
): NetworkRepository = DefaultNetworkRepository(store, vault, DefaultProtocolClientFactory(SsdpClient(multicast)))

internal class DefaultNetworkRepository(
    private val store: NetworkServerStore,
    private val vault: CredentialVault,
    private val clients: ProtocolClientFactory,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : NetworkRepository {

    private val open = ConcurrentHashMap<String, ProtocolClient>()

    override val servers: StateFlow<List<NetworkServer>> = store.servers

    override suspend fun check(server: NetworkServer, password: String?) = blocking {
        val client = clients.create(server, password ?: vault.read(server.id).orEmpty()) {}
        try {
            client.list(server.rootPath)
        } finally {
            client.close()
        }
        Unit
    }

    override suspend fun save(server: NetworkServer, password: String?) {
        withContext(io) { if (password != null) vault.write(server.id, password) }
        synchronized(store) { store.upsert(server) }
        disconnect(server.id)
    }

    override suspend fun remove(serverId: String) {
        synchronized(store) { store.remove(serverId) }
        withContext(io) { vault.delete(serverId) }
        disconnect(serverId)
    }

    override suspend fun list(serverId: String, path: String): List<NetworkEntry> =
        blocking { client(serverId).list(path) }

    override fun canRead(uri: String): Boolean = NetworkMediaUri.matches(uri)

    override fun open(uri: String, position: Long): RemoteMediaStream {
        val media = NetworkMediaUri.parse(uri) ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)
        return client(media.serverId).open(media.path, position)
    }

    /** Cancelling interrupts the call; its interruption must not surface as a server failure. */
    private suspend fun <T> blocking(block: () -> T): T = try {
        runInterruptible(io, block)
    } catch (error: RemoteMediaException) {
        currentCoroutineContext().ensureActive()
        throw error
    }

    private fun client(serverId: String): ProtocolClient {
        open[serverId]?.let { return it }
        // A server removed while its video was still in the history.
        val server = store.find(serverId) ?: throw RemoteMediaException(RemoteFailure.NOT_FOUND)
        return synchronized(this) {
            open.getOrPut(serverId) { clients.create(server, vault.read(serverId).orEmpty(), ::relocate) }
        }
    }

    /** Keeps only the new address: the server may have been renamed or removed meanwhile. */
    private fun relocate(moved: NetworkServer) = synchronized(store) {
        val saved = store.find(moved.id) ?: return@synchronized
        store.upsert(saved.copy(host = moved.host, port = moved.port, device = moved.device))
    }

    /** Closing says goodbye over the network, so it must not run on the caller's (main) thread. */
    private suspend fun disconnect(serverId: String) {
        val client = open.remove(serverId) ?: return
        withContext(io) { runCatching { client.close() } }
    }
}

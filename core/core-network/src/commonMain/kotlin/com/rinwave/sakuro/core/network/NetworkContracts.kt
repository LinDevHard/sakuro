package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteMediaReader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Saved servers and their files. It is also the [RemoteMediaReader] playback engines read from.
 * Suspending calls fail with [com.rinwave.sakuro.core.model.RemoteMediaException].
 */
interface NetworkRepository : RemoteMediaReader {
    val servers: StateFlow<List<NetworkServer>>

    /**
     * Connects and lists the root folder of a server that may not be saved yet.
     * A null [password] uses the saved one.
     */
    suspend fun check(server: NetworkServer, password: String?)

    /** Adds or replaces a server. A null [password] keeps the saved one. */
    suspend fun save(server: NetworkServer, password: String?)

    /** Forgets the server and its password. */
    suspend fun remove(serverId: String)

    /** Everything in [path], unsorted. */
    suspend fun list(serverId: String, path: String): List<NetworkEntry>
}

/** Keeps secrets apart from ordinary settings: server passwords by server id and the OpenSubtitles API key. */
interface CredentialVault {
    /** Null when there is none or it can no longer be decrypted (a restored backup). */
    fun read(id: String): String?

    fun write(id: String, secret: String)

    fun delete(id: String)
}

/** Finds servers that announce themselves on the local network, for as long as it is collected. */
fun interface ServerDiscovery {
    fun servers(): Flow<List<DiscoveredServer>>

    /** Searches both ways at once. */
    operator fun plus(other: ServerDiscovery): ServerDiscovery =
        ServerDiscovery { combine(servers(), other.servers()) { first, second -> first + second } }

    companion object {
        val None: ServerDiscovery = ServerDiscovery { flowOf(emptyList()) }
    }
}

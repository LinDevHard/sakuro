package com.rinwave.sakuro.feature.network

import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NetworkServer
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeRepository : NetworkRepository {
    override val servers = MutableStateFlow(emptyList<NetworkServer>())
    val folders = mutableMapOf<String, List<NetworkEntry>>()
    val listed = mutableListOf<String>()
    val saved = mutableListOf<Pair<NetworkServer, String?>>()
    var checkError: (NetworkServer) -> RemoteMediaException? = { null }
    var listError: RemoteMediaException? = null

    override suspend fun check(server: NetworkServer, password: String?) {
        checkError(server)?.let { throw it }
    }

    override suspend fun save(server: NetworkServer, password: String?) {
        saved += server to password
        servers.value = servers.value.filterNot { it.id == server.id } + server
    }

    override suspend fun remove(serverId: String) {
        servers.value = servers.value.filterNot { it.id == serverId }
    }

    override suspend fun list(serverId: String, path: String): List<NetworkEntry> {
        listed += path
        listError?.let { throw it }
        return folders[path].orEmpty()
    }

    override fun canRead(uri: String) = false
    override fun open(uri: String, position: Long): RemoteMediaStream = error("not used")
}

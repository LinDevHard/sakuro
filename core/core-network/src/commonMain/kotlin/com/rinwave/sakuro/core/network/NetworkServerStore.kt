package com.rinwave.sakuro.core.network

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The server list, without passwords. Call mutations serially. */
class NetworkServerStore(private val settings: Settings = Settings()) {

    val servers: StateFlow<List<NetworkServer>>
        field = MutableStateFlow(load())

    fun find(id: String): NetworkServer? = servers.value.firstOrNull { it.id == id }

    fun upsert(server: NetworkServer) {
        val current = servers.value
        val index = current.indexOfFirst { it.id == server.id }
        save(if (index < 0) current + server else current.toMutableList().apply { this[index] = server })
    }

    fun remove(id: String) = save(servers.value.filterNot { it.id == id })

    private fun save(servers: List<NetworkServer>) {
        settings.putString(KEY, json.encodeToString(serializer, servers))
        this.servers.value = servers
    }

    private fun load(): List<NetworkServer> = runCatching {
        json.decodeFromString(serializer, settings.getString(KEY, "[]"))
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY = "network_servers_v1"
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(NetworkServer.serializer())
    }
}

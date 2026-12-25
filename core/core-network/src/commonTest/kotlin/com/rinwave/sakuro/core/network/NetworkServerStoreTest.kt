package com.rinwave.sakuro.core.network

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkServerStoreTest {

    private val nas = NetworkServer("1", "NAS", NetworkProtocol.SMB, "nas.local", username = "me")
    private val cloud = NetworkServer("2", "", NetworkProtocol.WEBDAV, "cloud.example.com", secure = true)

    @Test
    fun survivesARestartAndKeepsOrderOnEdit() {
        val settings = MapSettings()
        NetworkServerStore(settings).apply {
            upsert(nas)
            upsert(cloud)
            upsert(nas.copy(name = "Home"))
        }
        assertEquals(listOf(nas.copy(name = "Home"), cloud), NetworkServerStore(settings).servers.value)
    }

    @Test
    fun removesOnlyTheGivenServer() {
        val store = NetworkServerStore(MapSettings())
        store.upsert(nas)
        store.upsert(cloud)
        store.remove("1")
        assertEquals(listOf(cloud), store.servers.value)
    }

    @Test
    fun startsEmptyOnDamagedData() {
        assertEquals(emptyList(), NetworkServerStore(MapSettings("network_servers_v1" to "{oops")).servers.value)
    }

    @Test
    fun defaultPortsFollowTls() {
        assertEquals(80, cloud.copy(secure = false).effectivePort)
        assertEquals(443, cloud.effectivePort)
        assertEquals(8080, cloud.copy(port = 8080).effectivePort)
        assertEquals("cloud.example.com", cloud.displayName)
    }
}

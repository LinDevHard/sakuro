package com.rinwave.sakuro.feature.network

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.network.DiscoveredServer
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.UpnpDevice
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkComponentTest {

    private val repository = FakeRepository()
    private val found = MutableStateFlow(emptyList<DiscoveredServer>())
    private val lifecycle = LifecycleRegistry()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun component() = NetworkComponent(
        DefaultComponentContext(lifecycle), repository, ServerDiscovery { found }, PlaybackHistoryStore(MapSettings()),
        onOutput = {},
    ).also {
        lifecycle.resume()
        it.setLocalNetworkGranted(true)
    }

    private fun dlna(udn: String, host: String = "192.168.1.20") =
        DiscoveredServer("Media", NetworkProtocol.DLNA, host, 8200, device = UpnpDevice(udn, "/desc.xml"))

    @Test
    fun theHostSeesWhetherAServerIsOpen() {
        val component = component()
        assertFalse(component.isInsideServer.value)
        component.addServer(dlna("uuid:a"))
        assertTrue(component.isInsideServer.value)
        component.onBackToHub()
        assertFalse(component.isInsideServer.value)
    }

    @Test
    fun aMediaServerOpensWithoutAForm() {
        val component = component()
        component.addServer(dlna("uuid:a"))
        assertNull(component.editor.value)
        val saved = repository.servers.value.single()
        assertEquals(saved, component.browser.value?.server)
        assertEquals("Media", saved.name)
        assertEquals("uuid:a", saved.device?.udn)

        component.onBackToHub()
        component.renameServer(saved, " Home ")
        assertEquals(saved.copy(name = "Home"), repository.servers.value.single())
    }

    @Test
    fun otherServersStillOpenTheForm() {
        val component = component()
        component.addServer(DiscoveredServer("NAS", NetworkProtocol.SMB, "192.168.1.5", 445))
        assertNotNull(component.editor.value)
        assertEquals(emptyList(), repository.servers.value)
    }

    @Test
    fun nearbyHidesOnlyTheSavedMediaServer() {
        val component = component()
        component.addServer(dlna("uuid:a"))
        component.onBackToHub()
        // The saved one under a new address, and another server on the same machine.
        found.value = listOf(dlna("uuid:a", "192.168.1.77"), dlna("uuid:b"))
        assertEquals(listOf("uuid:b"), component.nearby.value.map { it.device?.udn })
    }
}

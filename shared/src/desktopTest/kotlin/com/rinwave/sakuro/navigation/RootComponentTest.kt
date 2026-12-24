package com.rinwave.sakuro.navigation

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.SampleVideoLibrary
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.network.InMemoryCredentialVault
import com.rinwave.sakuro.core.network.NetworkServerStore
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.networkRepository
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.HomeSection
import com.rinwave.sakuro.di.RootFactories
import com.rinwave.sakuro.feature.bench.BenchComponentFactory
import com.rinwave.sakuro.feature.library.LibraryComponentFactory
import com.rinwave.sakuro.feature.network.NetworkComponentFactory
import com.rinwave.sakuro.feature.network.NetworkOutput
import com.rinwave.sakuro.feature.player.PlayerComponentFactory
import com.rinwave.sakuro.feature.settings.SettingsComponentFactory
import com.rinwave.sakuro.navigation.RootComponent.Child
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class RootComponentTest {

    private val back = BackDispatcher()
    private val lifecycle = LifecycleRegistry()
    private val settings = MapSettings()
    private lateinit var fromNetwork: (NetworkOutput) -> Unit

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun root(): RootComponent {
        val history = PlaybackHistoryStore(settings)
        val network = NetworkComponentFactory(
            networkRepository(NetworkServerStore(settings), InMemoryCredentialVault()),
            ServerDiscovery.None,
            history,
        )
        return RootComponent(
            DefaultComponentContext(lifecycle, backHandler = back),
            RootFactories(
                library = LibraryComponentFactory(SampleVideoLibrary(), LibraryPreferencesStore(settings), history),
                network = NetworkComponentFactory { context, onOutput ->
                    fromNetwork = onOutput
                    network.create(context, onOutput)
                },
                player = PlayerComponentFactory { _, _, _ -> error("not used") },
                settings = SettingsComponentFactory { _, _ -> error("not used") },
                bench = BenchComponentFactory { _, _ -> error("not used") },
                preferences = SakuroSettings(defaultEngine = EngineType.FAKE),
            ),
        ).also { lifecycle.resume() }
    }

    private val RootComponent.active get() = stack.value.active.instance

    @Test
    fun theNetworkSectionReplacesTheLibraryAndReturnsToTheSameOne() {
        val root = root()
        val library = assertIs<Child.Library>(root.active)
        library.component.openSection(HomeSection.Network)
        assertIs<Child.Network>(root.active)

        fromNetwork(NetworkOutput.OpenSection(HomeSection.Folders))
        assertSame(library, root.active)
        assertEquals(1, root.stack.value.items.size)
        // The library, not the host, remembers its tab: the folders are what it opened.
        assertEquals(true, settings.getBooleanOrNull("library_last_folders"))
    }

    @Test
    fun aDoubleTapOpensTheNetworkOnce() {
        val root = root()
        val library = assertIs<Child.Library>(root.active)
        repeat(2) { library.component.openSection(HomeSection.Network) }
        assertEquals(2, root.stack.value.items.size)
    }

    @Test
    fun backLeadsFromTheNetworkToTheLibrary() {
        val root = root()
        assertIs<Child.Library>(root.active).component.openSection(HomeSection.Network)
        back.back()
        assertIs<Child.Library>(root.active)
    }
}

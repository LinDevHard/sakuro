package com.rinwave.sakuro.home

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.SampleVideoLibrary
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.network.InMemoryCredentialVault
import com.rinwave.sakuro.core.network.NetworkServerStore
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.networkRepository
import com.rinwave.sakuro.core.network.openSubtitles
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.di.RootFactories
import com.rinwave.sakuro.feature.bench.BenchComponentFactory
import com.rinwave.sakuro.feature.library.LibraryComponentFactory
import com.rinwave.sakuro.feature.library.LibraryOutput
import com.rinwave.sakuro.feature.library.LibraryTab
import com.rinwave.sakuro.feature.network.NetworkComponentFactory
import com.rinwave.sakuro.feature.network.NetworkOutput
import com.rinwave.sakuro.feature.opensubtitles.OpenSubtitlesFactory
import com.rinwave.sakuro.feature.player.PlayerComponentFactory
import com.rinwave.sakuro.feature.settings.SettingsComponentFactory
import com.rinwave.sakuro.home.HomeComponent.Child
import com.rinwave.sakuro.home.HomeComponent.State
import com.rinwave.sakuro.navigation.RootComponent
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class HomeComponentTest {

    private val back = BackDispatcher()
    private val lifecycle = LifecycleRegistry()
    private val context = DefaultComponentContext(lifecycle, backHandler = back)
    private val settings = MapSettings()
    private val history = PlaybackHistoryStore(settings)
    private val preferences = SakuroSettings(defaultEngine = EngineType.FAKE)
    private val outputs = mutableListOf<HomeOutput>()
    private lateinit var fromLibrary: (LibraryOutput) -> Unit
    private lateinit var fromNetwork: (NetworkOutput) -> Unit

    private val library = LibraryComponentFactory(
        MediaCatalogRepository(SampleVideoLibrary()),
        LibraryPreferencesStore(settings),
        history,
        FolderChoicesStore(settings),
        Dispatchers.Unconfined,
    )
    private val network = NetworkComponentFactory(
        networkRepository(NetworkServerStore(settings), InMemoryCredentialVault()),
        ServerDiscovery.None,
        history,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun home() = HomeComponent(
        context,
        { context, onOutput ->
            fromLibrary = onOutput
            library.create(context, onOutput)
        },
        { context, onOutput ->
            fromNetwork = onOutput
            network.create(context, onOutput)
        },
        preferences.supportReminders,
        outputs::add,
    ).also { lifecycle.resume() }

    private val HomeComponent.active get() = stack.value.active.instance

    @Test
    fun theNetworkReplacesTheLibraryAndReturnsToTheSameOne() {
        val home = home()
        val library = assertIs<Child.Library>(home.active)
        home.openSection(HomeSection.Network)
        assertIs<Child.Network>(home.active)
        assertEquals(State(HomeSection.Network), home.state.value)

        home.openSection(HomeSection.Folders)
        assertSame(library, home.active)
        assertEquals(1, home.stack.value.items.size)
        assertEquals(State(HomeSection.Folders), home.state.value)
    }

    @Test
    fun theDockFollowsTheTabTheLibraryShows() {
        val home = home()
        assertIs<Child.Library>(home.active).component.openTab(LibraryTab.Folders)
        assertEquals(State(HomeSection.Folders), home.state.value)
    }

    @Test
    fun aDoubleTapOpensTheNetworkOnce() {
        val home = home()
        repeat(2) { home.openSection(HomeSection.Network) }
        assertEquals(2, home.stack.value.items.size)
    }

    @Test
    fun backLeadsFromTheNetworkToTheTabItWasOpenedFrom() {
        val home = home()
        home.openSection(HomeSection.Folders)
        home.openSection(HomeSection.Network)
        back.back()
        assertEquals(State(HomeSection.Folders), home.state.value)
    }

    @Test
    fun videosAndSettingsAreLeftToTheRoot() {
        val home = home()
        fromLibrary(LibraryOutput.OpenVideo("file:a", "A", resume = true))
        fromLibrary(LibraryOutput.OpenSettings)
        home.openSection(HomeSection.Network)
        fromNetwork(NetworkOutput.OpenVideo("https://b", "B", mapOf("Referer" to "c")))
        assertEquals(
            listOf(
                HomeOutput.OpenVideo("file:a", "A", resume = true),
                HomeOutput.OpenSettings,
                HomeOutput.OpenVideo("https://b", "B", mapOf("Referer" to "c")),
            ),
            outputs,
        )
    }

    @Test
    fun theRootKeepsHomeWhileSectionsChange() {
        val root = RootComponent(
            context,
            RootFactories(
                library = library,
                network = network,
                player = PlayerComponentFactory { _, _, _, _ -> error("not used") },
                settings = SettingsComponentFactory { _, _ -> error("not used") },
                bench = BenchComponentFactory { _, _ -> error("not used") },
                preferences = preferences,
                openSubtitles = OpenSubtitlesFactory(
                    openSubtitles(InMemoryCredentialVault(), MapSettings(), File("unused"), "test"), preferences,
                ),
            ),
        ).also { lifecycle.resume() }
        val home = assertIs<RootComponent.Child.Home>(root.stack.value.active.instance)
        home.component.openSection(HomeSection.Network)
        assertSame(home, root.stack.value.active.instance)
        back.back()
        assertEquals(State(HomeSection.Videos), home.component.state.value)
    }
}

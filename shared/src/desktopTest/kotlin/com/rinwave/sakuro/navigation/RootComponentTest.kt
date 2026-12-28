package com.rinwave.sakuro.navigation

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.adaptive.StaticDeviceStatusMonitor
import com.rinwave.sakuro.core.detect.FilenameContentClassifier
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.SampleVideoLibrary
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.GpuInfoProvider
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.network.InMemoryCredentialVault
import com.rinwave.sakuro.core.network.NetworkServerStore
import com.rinwave.sakuro.core.network.ServerDiscovery
import com.rinwave.sakuro.core.network.networkRepository
import com.rinwave.sakuro.core.network.openSubtitles
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.NoMediaCache
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.upscale.NoopShaderInspector
import com.rinwave.sakuro.core.upscale.NoopUserShaderStore
import com.rinwave.sakuro.core.upscale.PinnedPresetStore
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.UserPresetStore
import com.rinwave.sakuro.di.RootFactories
import com.rinwave.sakuro.feature.bench.BenchComponentFactory
import com.rinwave.sakuro.feature.library.LibraryComponentFactory
import com.rinwave.sakuro.feature.library.LibraryOutput
import com.rinwave.sakuro.feature.network.NetworkComponentFactory
import com.rinwave.sakuro.feature.network.NetworkOutput
import com.rinwave.sakuro.feature.opensubtitles.OpenSubtitlesFactory
import com.rinwave.sakuro.feature.player.PlayerComponentFactory
import com.rinwave.sakuro.feature.player.PlayerDependencies
import com.rinwave.sakuro.feature.player.PlayerOutput
import com.rinwave.sakuro.feature.settings.SettingsComponentFactory
import com.rinwave.sakuro.feature.settings.SettingsOutput
import com.rinwave.sakuro.home.HomeSection
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Real components on a real stack; outputs are sent the way the screens would send them. */
@OptIn(ExperimentalCoroutinesApi::class)
class RootComponentTest {

    private val lifecycle = LifecycleRegistry()
    private val back = BackDispatcher()

    private lateinit var library: (LibraryOutput) -> Unit
    private lateinit var network: (NetworkOutput) -> Unit
    private lateinit var player: (PlayerOutput) -> Unit
    private var resumed: Boolean? = null
    private lateinit var settings: (SettingsOutput) -> Unit

    private lateinit var root: RootComponent

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        root = RootComponent(
            DefaultComponentContext(lifecycle = lifecycle, backHandler = back),
            capturingOutputs(factories()),
        )
        lifecycle.resume()
    }

    @AfterTest
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    @Test
    fun repeatedTapOnSettingsOpensOneScreen() {
        library(LibraryOutput.OpenSettings)
        library(LibraryOutput.OpenSettings)

        assertEquals(listOf("Home", "Settings"), screens())
    }

    @Test
    fun repeatedTapOnBenchmarkOpensOneScreen() {
        library(LibraryOutput.OpenSettings)
        settings(SettingsOutput.OpenBench)
        settings(SettingsOutput.OpenBench)

        assertEquals(listOf("Home", "Settings", "Bench"), screens())
    }

    @Test
    fun nextVideoReplacesThePlayerAndKeepsTheScreenBehindIt() {
        openNetwork()
        network(NetworkOutput.OpenVideo("https://example.com/1.mp4", "1"))
        player(PlayerOutput.OpenVideo("https://example.com/2.mp4", "2"))

        assertEquals(listOf("Home", "Player"), screens())
        assertEquals("https://example.com/2.mp4", activePlayer().component.media.uri)
        assertEquals(HomeSection.Network, home().state.value.section)
    }

    @Test
    fun onlyTheContinueButtonSkipsTheResumeQuestion() {
        library(LibraryOutput.OpenVideo("content://media/1", "1", resume = true))
        assertEquals(true, resumed)

        player(PlayerOutput.OpenVideo("content://media/2", "2"))
        assertEquals(false, resumed)
    }

    @Test
    fun openingThePlayingVideoAgainKeepsItsPlayer() {
        root.openVideo("content://media/1", "1")
        val playing = activePlayer()

        root.openVideo("content://media/1", "1")

        assertSame(playing, activePlayer())
    }

    @Test
    fun reselectingTheSameFileStartsANewPlayer() {
        root.openVideo("content://media/1", "1")
        val failed = activePlayer()

        player(PlayerOutput.OpenVideo("content://media/1", "1", reselected = true))

        assertNotSame(failed, activePlayer())
        assertEquals(listOf("Home", "Player"), screens())
    }

    @Test
    fun systemBackLeavesScreensOneByOneAndStopsAtTheLibrary() {
        openNetwork()
        network(NetworkOutput.OpenVideo("https://example.com/1.mp4", "1"))

        assertTrue(back.back())
        assertEquals(listOf("Home"), screens())
        assertEquals(HomeSection.Network, home().state.value.section)
        assertTrue(back.back())
        assertEquals(HomeSection.Videos, home().state.value.section)
        assertFalse(back.back())
    }

    @Test
    fun theBackGestureAnimationLeavesBackToTheOpenScreenFirst() {
        library(LibraryOutput.OpenSettings)
        val screen = assertIs<RootComponent.Child.Settings>(root.stack.value.active.instance).component
        screen.openSupport()
        var animated = 0
        // As the animation does on every navigation: registered after everything on the screens.
        root.backHandler.register(BackCallback { animated++ })

        assertTrue(back.back())
        assertEquals(0, animated, "the section inside the settings closes first")

        assertTrue(back.back())
        assertEquals(1, animated)
        assertEquals(listOf("Home", "Settings"), screens())
    }

    private fun screens(): List<String?> = root.stack.value.items.map { it.instance::class.simpleName }

    private fun home() = assertIs<RootComponent.Child.Home>(root.stack.value.items.first().instance).component

    private fun openNetwork() = home().openSection(HomeSection.Network)

    private fun activePlayer() = assertIs<RootComponent.Child.Player>(root.stack.value.active.instance)

    private fun capturingOutputs(real: RootFactories) = real.copy(
        library = LibraryComponentFactory { context, onOutput ->
            library = onOutput
            real.library.create(context, onOutput)
        },
        network = NetworkComponentFactory { context, onOutput ->
            network = onOutput
            real.network.create(context, onOutput)
        },
        player = PlayerComponentFactory { context, media, resume, onOutput ->
            resumed = resume
            player = onOutput
            real.player.create(context, media, resume, onOutput)
        },
        settings = SettingsComponentFactory { context, onOutput ->
            settings = onOutput
            real.settings.create(context, onOutput)
        },
    )

    /** The real features over in-memory stores, so a test never touches the user's preferences. */
    private fun factories(): RootFactories {
        val preferences = SakuroSettings(defaultEngine = EngineType.FAKE, settings = MapSettings())
        val libraryPreferences = LibraryPreferencesStore(MapSettings())
        val history = PlaybackHistoryStore(MapSettings())
        val folderChoices = FolderChoicesStore(MapSettings())
        val catalog = MediaCatalogRepository(SampleVideoLibrary())
        val servers = networkRepository(NetworkServerStore(MapSettings()), InMemoryCredentialVault())
        val subtitles = openSubtitles(InMemoryCredentialVault(), MapSettings(), File("unused"), "test")
        val engines = EngineRegistry(listOf(IdleEngineFactory))
        val presets = PresetStores(UserPresetStore(MapSettings()), PinnedPresetStore(MapSettings()))
        val shaders = NoopUserShaderStore()
        val inspector = NoopShaderInspector()
        return RootFactories(
            library = LibraryComponentFactory(
                catalog, libraryPreferences, history, folderChoices, Dispatchers.Unconfined,
            ),
            network = NetworkComponentFactory(servers, ServerDiscovery.None, history),
            player = PlayerComponentFactory(
                PlayerDependencies(
                    settings = preferences,
                    engineRegistry = engines,
                    deviceStatusMonitor = StaticDeviceStatusMonitor(),
                    contentClassifier = FilenameContentClassifier(),
                    presetStores = presets,
                    userShaderStore = shaders,
                    shaderInspector = inspector,
                    history = history,
                    folderChoices = folderChoices,
                    catalog = catalog,
                    network = servers,
                ),
            ),
            settings = SettingsComponentFactory(
                preferences, engines, presets, shaders, inspector, NoMediaCache(), libraryPreferences,
            ),
            bench = BenchComponentFactory(engines, presets, shaders, GpuInfoProvider { null }),
            preferences = preferences,
            openSubtitles = OpenSubtitlesFactory(subtitles, preferences),
        )
    }

    /** Accepts every command and never plays: navigation does not depend on playback. */
    private class IdleEngine : PlayerEngine {
        override val state = MutableStateFlow(PlayerState())
        override val debugStats = emptyFlow<DebugStats>()
        override fun load(media: MediaSource) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun retry() = Unit
        override fun setAudioDelay(delayMs: Int) = Unit
        override fun setSubtitlePreferences(preferences: SubtitlePreferences) = Unit
        override fun selectTrack(track: TrackSelection) = Unit
        override fun addExternalSubtitles(subtitles: List<ExternalSubtitle>) = Unit
        override fun applyUpscale(profile: UpscaleProfile) = Unit
        override fun release() = Unit
    }

    private object IdleEngineFactory : PlayerEngineFactory {
        override val type = EngineType.FAKE
        override val features = emptySet<EngineFeature>()
        override fun create(): PlayerEngine = IdleEngine()
    }
}

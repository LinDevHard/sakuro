package com.rinwave.sakuro.feature.player

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.adaptive.DeviceStatusMonitor
import com.rinwave.sakuro.core.detect.ClassificationRequest
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.ContentDetection
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.model.DeviceStatus
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.RemoteMediaStream
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NetworkServer
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackStatus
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
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** A real [PlayerComponent] over in-memory stores; the test plays the engine, the device and the user. */
internal class PlayerFixture(val test: TestScope) {
    val lifecycle = LifecycleRegistry()
    val back = BackDispatcher()
    val settings = SakuroSettings(defaultEngine = EngineType.MEDIA3, settings = MapSettings())
    val history = PlaybackHistoryStore(MapSettings())
    val folderChoices = FolderChoicesStore(MapSettings())
    val pins = PinnedPresetStore(MapSettings())
    val engine = ScriptedEngine()
    var engineFeatures = EngineFeature.entries.toSet()
    val device = MutableStateFlow(DeviceStatus())
    val detection = MutableStateFlow(ContentDetection.UNKNOWN)
    var classifications = 0

    /** The analysis ends with its first answer instead of refining it. */
    var detectionEnds = false
    val server = FakeServer()
    var library: List<VideoItem> = emptyList()
    val outputs = mutableListOf<PlayerOutput>()
    lateinit var player: PlayerComponent

    fun open(uri: String = EPISODE_1, title: String = "1.mkv", resume: Boolean = false): PlayerComponent {
        val deps = PlayerDependencies(
            settings = settings,
            engineRegistry = EngineRegistry(EngineType.entries.map(::Factory)),
            deviceStatusMonitor = object : DeviceStatusMonitor {
                override val status = device
            },
            contentClassifier = object : ContentClassifier {
                override fun classify(request: ClassificationRequest): Flow<ContentDetection> =
                    (if (detectionEnds) detection.take(1) else detection).onStart { classifications++ }
            },
            presetStores = PresetStores(UserPresetStore(MapSettings()), pins),
            userShaderStore = NoopUserShaderStore(),
            shaderInspector = NoopShaderInspector(),
            history = history,
            folderChoices = folderChoices,
            catalog = MediaCatalogRepository(
                object : MediaLibrary {
                    override suspend fun scan() = error("Opening a video must not scan the library")
                    override suspend fun folderOf(uri: String) = library
                },
            ),
            network = server,
        )
        val context = DefaultComponentContext(lifecycle = lifecycle, backHandler = back)
        player = PlayerComponentFactory(deps).create(context, MediaSource(uri, title), resume, outputs::add)
        lifecycle.resume()
        return player
    }

    /** Opens the first of three episodes of one folder. */
    fun openEpisode(autoPlayNext: Boolean? = false, uri: String = EPISODE_1): PlayerComponent {
        library = listOf(EPISODE_1, EPISODE_2, EPISODE_3).mapIndexed { index, episode ->
            VideoItem(episode, "${index + 1}.mkv", episode, durationMs = DURATION, folderId = "folder")
        }
        autoPlayNext?.let(history::setAutoPlayNext)
        return open(uri)
    }

    fun playing(positionMs: Long = 0, durationMs: Long = DURATION) = engine.state.update {
        it.copy(
            status = PlaybackStatus.READY, isPlaying = true, positionMs = positionMs, durationMs = durationMs,
        )
    }

    fun ended() = engine.state.update {
        it.copy(status = PlaybackStatus.ENDED, isPlaying = false, positionMs = DURATION, durationMs = DURATION)
    }

    private inner class Factory(override val type: EngineType) : PlayerEngineFactory {
        override val features get() = engineFeatures
        override fun create(): PlayerEngine = engine.also { it.type = type }
    }

    companion object {
        const val EPISODE_1 = "content://media/1"
        const val EPISODE_2 = "content://media/2"
        const val EPISODE_3 = "content://media/3"
        const val DURATION = 600_000L
    }
}

/** Runs [block] with the component's coroutines on the test clock. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun playerTest(block: suspend PlayerFixture.() -> Unit) = runTest {
    Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
    val fixture = PlayerFixture(this)
    try {
        fixture.block()
    } finally {
        fixture.lifecycle.destroy()
        Dispatchers.resetMain()
    }
}

/** Records every command; its state changes only when the test says so. */
internal class ScriptedEngine : PlayerEngine {
    var type: EngineType? = null
    val calls = mutableListOf<String>()
    val profiles = mutableListOf<UpscaleProfile>()
    val subtitles = mutableListOf<ExternalSubtitle>()
    val selections = mutableListOf<TrackSelection>()
    var preferences = SubtitlePreferences()
    var previous: (() -> Unit)? = null
    var next: (() -> Unit)? = null

    override val state = MutableStateFlow(PlayerState())
    override val debugStats = MutableStateFlow(DebugStats())

    /** The calls made while [block] ran. */
    fun during(block: () -> Unit): List<String> {
        val before = calls.size
        block()
        return calls.drop(before)
    }

    override fun load(media: MediaSource) { calls += "load ${media.uri}" }
    override fun play() { calls += "play" }
    override fun pause() { calls += "pause" }
    override fun seekTo(positionMs: Long) { calls += "seek $positionMs" }
    override fun setSpeed(speed: Float) {
        calls += "speed $speed"
    }
    override fun setMuted(muted: Boolean) { calls += "muted $muted" }
    override fun setAudioDelay(delayMs: Int) { calls += "audio delay $delayMs" }
    override fun retry() { calls += "retry" }
    override fun setBackground(background: Boolean) { calls += "background $background" }
    override fun setQueueNavigation(previous: (() -> Unit)?, next: (() -> Unit)?) {
        this.previous = previous
        this.next = next
    }
    override fun selectTrack(track: TrackSelection) { selections += track }
    override fun addExternalSubtitles(subtitles: List<ExternalSubtitle>) { this.subtitles += subtitles }
    override fun setSubtitlePreferences(preferences: SubtitlePreferences) { this.preferences = preferences }
    override fun applyUpscale(profile: UpscaleProfile) { profiles += profile }
    override fun release() { calls += "release" }
}

/** One server; [folders] maps a path to its listing. */
internal class FakeServer : NetworkRepository {
    var folders: Map<String, List<NetworkEntry>> = emptyMap()
    override val servers = MutableStateFlow(emptyList<NetworkServer>())
    override suspend fun check(server: NetworkServer, password: String?) = Unit
    override suspend fun save(server: NetworkServer, password: String?) = Unit
    override suspend fun remove(serverId: String) = Unit
    override suspend fun list(serverId: String, path: String) = folders[path].orEmpty()
    override fun canRead(uri: String) = false
    override fun open(uri: String, position: Long): RemoteMediaStream = error("Not read in these tests")
}

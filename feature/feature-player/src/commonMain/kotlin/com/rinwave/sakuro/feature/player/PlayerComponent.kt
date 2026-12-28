package com.rinwave.sakuro.feature.player

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.doOnPause
import com.arkivanov.essenty.lifecycle.doOnResume
import com.arkivanov.essenty.lifecycle.doOnStart
import com.arkivanov.essenty.lifecycle.doOnStop
import com.rinwave.sakuro.core.adaptive.DeviceStatusMonitor
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.LocalHosts
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.SkipSegment
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.componentScope
import com.rinwave.sakuro.core.ui.isInPipNow
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.UserShaderStore
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Suppress("LongParameterList")
public class PlayerComponent internal constructor(
    componentContext: ComponentContext,
    public val media: MediaSource,
    resume: Boolean,
    internal val settings: SakuroSettings,
    engineRegistry: EngineRegistry,
    deviceStatusMonitor: DeviceStatusMonitor,
    contentClassifier: ContentClassifier,
    presetStores: PresetStores,
    userShaderStore: UserShaderStore,
    internal val shaderInspector: ShaderInspector,
    history: PlaybackHistoryStore,
    folderChoices: FolderChoicesStore,
    catalog: MediaCatalogRepository,
    network: NetworkRepository,
    private val onOutput: (PlayerOutput) -> Unit,
) : ComponentContext by componentContext {

    private val scope = componentScope()

    /** Set when the video lies on a saved network server. */
    private val networkMedia: NetworkMediaUri? = NetworkMediaUri.parse(media.uri)
    internal val isOnServer: Boolean = networkMedia != null

    /** Only Media3 reads files from servers; everything else follows the user's choice. */
    private val wantedEngine = if (isOnServer) EngineType.MEDIA3 else settings.engineType.value

    /** What the active engine can do; the screen offers nothing else. */
    internal val engineFeatures: Set<EngineFeature> = engineRegistry.features(wantedEngine)

    private val engine: PlayerEngine = engineRegistry.create(wantedEngine)

    /** Only for the video surface, which draws a particular engine; commands go through the parts below. */
    internal val surfaceEngine: PlayerEngine get() = engine

    internal val playback = PlaybackControls(engine, settings)

    private val localFolder: Deferred<List<VideoItem>> =
        scope.async { if (networkMedia == null) catalog.folderOf(media.uri) else emptyList() }

    /** Filled first: when the folder is known at once, the video starts with the right preset. */
    private val folder = FolderMemory(folderChoices).also { memory ->
        if (networkMedia != null) {
            memory.onFolderKnown(networkMedia.copy(path = networkMedia.parentPath).toString())
        } else {
            scope.launch {
                localFolder.await().firstOrNull { it.uri == media.uri }
                    ?.let { memory.onFolderKnown(it.folderId.ifBlank { it.folderName }) }
            }
        }
    }

    internal val tracks = TrackControls(engine, settings, scope, folder)

    internal val upscale = UpscaleSession(
        media = media,
        engine = engine,
        settings = settings,
        presetStores = presetStores,
        userShaderStore = userShaderStore,
        contentClassifier = contentClassifier,
        deviceStatusMonitor = deviceStatusMonitor,
        scope = scope,
        folder = folder,
        mayOfferAuto = !isOnServer && !StreamUrl.isRemote(media.uri),
    )

    internal val progress = WatchProgress(
        uri = media.uri,
        resumeAtOnce = resume,
        history = history,
        engine = engine,
        scope = scope,
        mayPlay = { lifecycle.state == Lifecycle.State.RESUMED || isInPipNow() },
    )

    internal val queue = PlaybackQueue(
        media = media,
        networkMedia = networkMedia,
        network = network,
        localFolder = localFolder::await,
        history = history,
        settings = settings,
        engine = engine,
        scope = scope,
        shouldAdvance = progress::shouldAdvance,
        open = { video ->
            progress.save(force = true)
            onOutput(PlayerOutput.OpenVideo(video.uri, video.title))
        },
    )

    /** Touch lock; while it holds, system back only brings up the unlock button. */
    private val screenLock = ScreenLock()
    internal val screenLockState: StateFlow<ScreenLock.State> = screenLock.state
    private val lockedBackCallback = BackCallback(isEnabled = false) { screenLock.onBlockedInput() }

    private var pausedIntoPip = false

    init {
        engine.load(media)
        engine.attachMediaSession()
        if (progress.awaitingStart) engine.pause()
        lockBackWithScreen()
        followLifecycle()
        tracks.start()
        countViewing()
        queue.load()
        progress.start()
        queue.start()
        upscale.start()
    }

    private fun lockBackWithScreen() {
        backHandler.register(lockedBackCallback)
        scope.launch { screenLock.state.collect { lockedBackCallback.isEnabled = it.locked } }
        // An error or a finished live stream puts up a full-screen choice: it must stay reachable.
        scope.launch {
            engine.state
                .map { it.status == PlaybackStatus.ERROR || it.liveEnded }
                .distinctUntilChanged()
                .filter { it }
                .collect { screenLock.unlock() }
        }
    }

    private fun followLifecycle() {
        // In PiP the activity is "paused", but the video must keep playing. With background
        // playback on, a pause (shade, dialog, split screen) does not stop it either.
        lifecycle.doOnPause {
            progress.save(force = true)
            pausedIntoPip = isInPipNow()
            if (!pausedIntoPip && !settings.backgroundPlayback.value) engine.pause()
        }
        lifecycle.doOnResume { pausedIntoPip = false }
        lifecycle.doOnStop {
            when {
                // Stopped while in PiP = the user closed the PiP window: that means "stop".
                pausedIntoPip -> engine.pause()
                settings.backgroundPlayback.value && EngineFeature.BACKGROUND_PLAYBACK in engineFeatures -> {
                    upscale.onHidden()
                    engine.setBackground(true)
                }
                else -> engine.pause()
            }
        }
        lifecycle.doOnStart {
            upscale.onShown()
            engine.setBackground(false)
        }
        lifecycle.doOnDestroy {
            progress.save(force = true)
            engine.release()
        }
    }

    /** A video watched for a while counts towards the support reminder. */
    private fun countViewing() {
        scope.launch {
            engine.state.map { it.isPlaying }.distinctUntilChanged().collectLatest { playing ->
                if (playing) {
                    delay(MIN_VIEWING_MS)
                    settings.supportReminders.recordViewing()
                }
            }
        }
    }

    /**
     * Skips an opening/ending chapter. An ending that runs to the end of the file goes straight
     * to the next video when autoplay would have opened it anyway.
     */
    internal fun skipSegment(segment: SkipSegment) {
        val duration = engine.state.value.durationMs
        val endsTheVideo = segment.endMs >= duration - END_OF_MEDIA_SLACK_MS
        if (endsTheVideo && queue.autoPlayNext.value && queue.nextVideo.value != null) {
            queue.playNext()
        } else {
            engine.seekTo(segment.endMs)
        }
    }

    internal fun reopenLocalFile(uri: String, title: String) {
        onOutput(PlayerOutput.OpenVideo(uri, title, reselected = true))
    }

    /** Re-prepares after a network/server failure, keeping the current processing. */
    internal fun retry() = engine.retry()

    /** Adds a downloaded subtitle; returns whether the engine has switched to it. */
    public suspend fun attachSubtitle(uri: String, title: String): Boolean = tracks.attachSubtitle(uri, title)

    /** The host this video comes from; null for local files. */
    internal val networkHost: String? = networkMedia
        ?.let { video -> network.servers.value.firstOrNull { it.id == video.serverId }?.host }
        ?: StreamUrl.hostOf(media.uri)

    /** A saved server may be at home even under a public name; a link is judged by its address. */
    internal val mayBeLocal: Boolean = isOnServer || networkHost?.let(LocalHosts::matches) == true

    /** The user declined access that this video most likely needs. */
    internal val localNetworkDenied: StateFlow<Boolean>
        field = MutableStateFlow(false)

    internal fun onLocalNetworkDenied() {
        localNetworkDenied.value = true
    }

    /** Starts over once the system lets the app into the local network. */
    internal fun onLocalNetworkGranted() {
        localNetworkDenied.value = false
        startOver()
        if (isOnServer) queue.load()
    }

    /** Whether the current item is a network link (offers "copy link" on errors). */
    internal val isRemote: Boolean = StreamUrl.isRemote(media.uri)

    /** Read over the network, from a link or a saved server: there is no local file to look into. */
    internal val isStreamed: Boolean = isRemote || isOnServer

    /** The last resort after a processing failure: plays the original picture until the video is closed. */
    internal fun retryWithoutProcessing() {
        upscale.disableProcessing()
        startOver()
    }

    /** Loads the video again; it still waits until it is known, and reached, where to continue. */
    private fun startOver() {
        engine.retry()
        if (progress.awaitingStart) engine.pause()
    }

    internal fun toggleDebugOverlay() = settings.setDebugOverlay(!settings.debugOverlay.value)

    internal fun onBack() = onOutput(PlayerOutput.Finished)

    internal fun lockScreen() {
        // The lock swallows the finger's release, so a held speed-up would never end.
        playback.stopSpeedBoost()
        screenLock.lock()
    }

    internal fun unlockScreen() = screenLock.unlock()

    internal fun onLockedInput() = screenLock.onBlockedInput()

    private companion object {
        const val MIN_VIEWING_MS = 120_000L
        const val END_OF_MEDIA_SLACK_MS = 1_000L
    }
}

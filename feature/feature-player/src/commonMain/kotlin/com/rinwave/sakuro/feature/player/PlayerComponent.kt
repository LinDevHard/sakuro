package com.rinwave.sakuro.feature.player

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.doOnPause
import com.arkivanov.essenty.lifecycle.doOnResume
import com.arkivanov.essenty.lifecycle.doOnStart
import com.arkivanov.essenty.lifecycle.doOnStop
import com.rinwave.sakuro.core.detect.ClassificationRequest
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.ContentDetection
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.nextVideoInFolder
import com.rinwave.sakuro.core.media.previousVideoInFolder
import com.rinwave.sakuro.core.model.DeviceStatus
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.LocalHosts
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.PlaybackHealth
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackHealthTracker
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.SkipSegment
import com.rinwave.sakuro.core.player.SkipSegments
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.componentScope
import com.rinwave.sakuro.core.ui.isInPipNow
import com.rinwave.sakuro.core.upscale.AdaptiveController
import com.rinwave.sakuro.core.upscale.AdaptiveReason
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.core.upscale.DeviceStatusMonitor
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.UserShaderStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Suppress("LongParameterList")
public class PlayerComponent internal constructor(
    componentContext: ComponentContext,
    public val media: MediaSource,
    private val settings: SakuroSettings,
    engineRegistry: EngineRegistry,
    deviceStatusMonitor: DeviceStatusMonitor,
    contentClassifier: ContentClassifier,
    presetStores: PresetStores,
    userShaderStore: UserShaderStore,
    internal val shaderInspector: ShaderInspector,
    private val history: PlaybackHistoryStore,
    private val mediaLibrary: MediaLibrary,
    private val network: NetworkRepository,
    private val onOutput: (PlayerOutput) -> Unit,
) : ComponentContext by componentContext {

    private val userPresets = presetStores.user
    private val pinnedPresets = presetStores.pinned

    private val scope = componentScope()

    /** Set when the video lies on a saved network server. */
    private val networkMedia: NetworkMediaUri? = NetworkMediaUri.parse(media.uri)
    internal val isOnServer: Boolean = networkMedia != null

    /** Only Media3 reads files from servers; everything else follows the user's choice. */
    private val wantedEngine = if (isOnServer) EngineType.MEDIA3 else settings.engineType.value

    /** The actual engine (the user's choice if available on the target). */
    internal val activeEngineType: EngineType = engineRegistry.resolve(wantedEngine)

    internal val engine: PlayerEngine = engineRegistry.create(wantedEngine)
    internal val subtitlePreferences = settings.subtitlePreferences
    internal val audioDelayMs: StateFlow<Int> = settings.audioDelayMs
    internal val autoPlayNext = history.autoPlayNext
    private val savedResumePosition = history.entry(media.uri)?.resumePositionMs ?: 0L
    private val session = PlaybackSessionState(savedResumePosition)
    internal val resumePosition: StateFlow<Long?>
        field = MutableStateFlow(savedResumePosition.takeIf { it > 0 })
    internal val nextVideo: StateFlow<VideoItem?>
        field = MutableStateFlow<VideoItem?>(null)
    internal val previousVideo: StateFlow<VideoItem?>
        field = MutableStateFlow<VideoItem?>(null)

    /** The end-of-video card: what plays next and, with autoplay, the countdown before it does. */
    internal val upNext: StateFlow<UpNext?>
        field = MutableStateFlow<UpNext?>(null)
    private var upNextCountdown: Job? = null

    /** Set by the screen, which knows how much time the user needs to act. */
    internal var upNextCountdownMs: Long = UP_NEXT_COUNTDOWN_MS
    internal val processingDisabled: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** "Auto" + built-in + user presets (docs/product/features.md §2.2). */
    internal val presets: StateFlow<List<UpscaleProfile>> = userPresets.presets
        .map { user -> listOf(AUTO_PRESET) + BuiltInPresets.all + user }
        .stateIn(scope, SharingStarted.Eagerly, listOf(AUTO_PRESET) + BuiltInPresets.all + userPresets.presets.value)

    internal val debugOverlay: StateFlow<Boolean> = settings.debugOverlay

    /** Touch lock; while it holds, system back only brings up the unlock button. */
    private val screenLock = ScreenLock()
    internal val screenLockState: StateFlow<ScreenLock.State> = screenLock.state
    private val lockedBackCallback = BackCallback(isEnabled = false) { screenLock.onBlockedInput() }

    /** Whether adaptive preset degradation is enabled (for the debug overlay indicator). */
    internal val adaptiveEnabled: StateFlow<Boolean> = settings.adaptiveEnabled

    /** Master switch for swipes/pinch in the player (docs/product/features.md §3.2). */
    internal val gesturesEnabled: StateFlow<Boolean> = settings.gesturesEnabled

    /** Per-gesture switches, honoured only while [gesturesEnabled] is on. */
    internal val gestureBrightness: StateFlow<Boolean> = settings.gestureBrightness
    internal val gestureVolume: StateFlow<Boolean> = settings.gestureVolume
    internal val gestureSeek: StateFlow<Boolean> = settings.gestureSeek
    internal val gestureZoom: StateFlow<Boolean> = settings.gestureZoom
    internal val gesturePip: StateFlow<Boolean> = settings.gesturePip

    /** Taps, long press and haptics (Settings → Controls). */
    internal val doubleTapSeek: StateFlow<Boolean> = settings.doubleTapSeek
    internal val doubleTapPlayPause: StateFlow<Boolean> = settings.doubleTapPlayPause
    internal val seekStepSec: StateFlow<Int> = settings.seekStepSec

    internal fun seekBySeconds(seconds: Int): Boolean {
        val playback = engine.state.value
        val target = playback.relativeSeekTarget(seconds) ?: return false
        if (target == playback.positionMs) return false
        engine.seekTo(target)
        return true
    }
    internal val longPressSpeedUp: StateFlow<Boolean> = settings.longPressSpeedUp
    internal val longPressSpeed: StateFlow<Float> = settings.longPressSpeed
    internal val sceneAccent = settings.sceneAccent
    internal val playerHaptics: StateFlow<Boolean> = settings.playerHaptics

    /** Swipe sensitivity multiplier (docs/product/features.md §3.2). */
    internal val gestureSensitivity: StateFlow<Float> = settings.gestureSensitivity

    /** The user's choice (including "auto"); the actually applied chain may differ. */
    internal val selectedPresetId: StateFlow<String>
        field = MutableStateFlow(initialPresetId())

    /**
     * A shader applied straight from the player, without saving a preset:
     * the chain is a single file and its `//!PARAM` values can be moved while
     * the video plays. Null — the selected preset is in charge.
     */
    internal val liveShader: StateFlow<LiveShader?>
        field = MutableStateFlow<LiveShader?>(null)

    /** What the user picked: a live shader wins over the preset while it is set. */
    private data class Selection(val presetId: String, val live: LiveShader?, val bypass: Boolean = false)

    private val selection = combine(selectedPresetId, liveShader, processingDisabled) { id, live, bypass ->
        Selection(id, live, bypass)
    }

    /** Shaders that can be applied live: imported files plus the bundled registry. */
    internal val shaderFiles: StateFlow<List<String>> = userShaderStore.shaders
        .map { imported -> imported + BundledShaders.all.map { it.fileName }.filterNot { it in imported } }
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            userShaderStore.shaders.value +
                BundledShaders.all.map { it.fileName }.filterNot { it in userShaderStore.shaders.value },
        )

    /**
     * The preset is pinned to this file (docs/product/features.md §1.3): the sheet's choice changes the pin,
     * not the global default.
     */
    internal val isPinned: StateFlow<Boolean> = pinnedPresets.pins
        .map { media.uri in it }
        .stateIn(scope, SharingStarted.Eagerly, media.uri in pinnedPresets.pins.value)

    internal val detection: StateFlow<ContentDetection>
        field = MutableStateFlow(ContentDetection.UNKNOWN)

    internal val adaptiveDecision: StateFlow<AdaptiveController.Decision?>
        field = MutableStateFlow<AdaptiveController.Decision?>(null)

    private val adaptiveController = AdaptiveController()
    private val healthTracker = PlaybackHealthTracker()
    private val backgroundGate = BackgroundAdaptiveGate()
    private val liveChangeLimiter = LiveChainChangeLimiter()
    private var lastRequestedProfile: UpscaleProfile? = null
    private var appliedProfile: UpscaleProfile
    private var pausedIntoPip = false
    private var viewportWidth = 0
    private var viewportHeight = 0

    init {
        appliedProfile = resolveUserProfile(Selection(selectedPresetId.value, null), detection.value)
        engine.setSubtitlePreferences(subtitlePreferences.value)
        engine.setUpscaleDisplayLimit(settings.upscaleDisplayLimit.value)
        engine.applyUpscale(appliedProfile)
        engine.load(media)
        engine.attachMediaSession()
        if (session.awaitingChoice) engine.pause()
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
        // In PiP the activity is "paused", but the video must keep playing. With background
        // playback on, a pause (shade, dialog, split screen) does not stop it either.
        lifecycle.doOnPause {
            saveProgress(force = true)
            pausedIntoPip = isInPipNow()
            if (!pausedIntoPip && !settings.backgroundPlayback.value) engine.pause()
        }
        lifecycle.doOnResume { pausedIntoPip = false }
        lifecycle.doOnStop {
            when {
                // Stopped while in PiP = the user closed the PiP window: that means "stop".
                pausedIntoPip -> engine.pause()
                settings.backgroundPlayback.value -> {
                    backgroundGate.onBackground()
                    engine.setBackground(true)
                }
                else -> engine.pause()
            }
        }
        lifecycle.doOnStart {
            backgroundGate.onForeground()
            engine.setBackground(false)
        }
        lifecycle.doOnDestroy {
            saveProgress(force = true)
            engine.release()
        }
        scope.launch { subtitlePreferences.collect { engine.setSubtitlePreferences(it) } }
        scope.launch {
            engine.state.map { it.isPlaying }.distinctUntilChanged().collectLatest { playing ->
                if (playing) {
                    delay(MIN_VIEWING_MS)
                    settings.supportReminders.recordViewing()
                }
            }
        }
        scope.launch { audioDelayMs.collect { engine.setAudioDelay(it) } }
        scope.launch { settings.upscaleDisplayLimit.collect { engine.setUpscaleDisplayLimit(it) } }
        loadNeighbours()
        scope.launch {
            engine.state.collect {
                applyPendingResume()
                saveProgress()
            }
        }
        scope.launch {
            combine(engine.state, nextVideo, autoPlayNext) { state, next, enabled ->
                if (session.shouldAdvance(state.status, enabled, next != null) && !state.liveEnded) next else null
            }.collect { next ->
                if (next != null) startUpNextCountdown(next)
            }
        }
        // Without autoplay the end card still offers the next video; leaving the end hides it.
        scope.launch {
            combine(
                engine.state.map { it.status == PlaybackStatus.ENDED && !it.liveEnded }.distinctUntilChanged(),
                nextVideo,
            ) { ended, next -> if (ended) next else null }
                .collect { next ->
                    if (next == null) {
                        upNextCountdown?.cancel()
                        upNext.value = null
                    } else if (upNext.value?.video != next) {
                        upNext.value = UpNext(next, secondsLeft = null)
                    }
                }
        }
        scope.launch {
            combine(previousVideo, nextVideo) { previous, next -> (previous != null) to (next != null) }
                .collect { (hasPrevious, hasNext) ->
                    engine.setQueueNavigation(
                        previous = if (hasPrevious) ::playPrevious else null,
                        next = if (hasNext) ::playNext else null,
                    )
                }
        }

        scope.launch {
            contentClassifier.classify(ClassificationRequest(uri = media.uri, title = media.title))
                .collect { detection.value = it }
        }
        // The adaptive loop (docs/architecture.md §5): the decision is recomputed on every
        // debug-stats snapshot and on any change of preset/class/device state.
        scope.launch {
            combine(
                engine.debugStats,
                deviceStatusMonitor.status,
                selection,
                detection,
                userPresets.presets,
            ) { stats, device, current, detection, _ ->
                // Always advance the tracker so its drop counter stays in step; use the result only
                // when the stats describe real on-screen playback.
                val health = healthTracker.update(stats)
                AdaptiveInputs(
                    resolveUserProfile(current, detection),
                    device,
                    if (backgroundGate.trustsFrameStats) health else PlaybackHealth(),
                )
            }.filter {
                // Hidden: keep the last decision; the engine would only defer a rebuild anyway.
                backgroundGate.acceptsDecisions
            }.combine(settings.adaptiveEnabled) { inputs, adaptive ->
                if (adaptive) {
                    adaptiveController.update(inputs.user, inputs.device, inputs.health)
                } else {
                    // The toggle is off — apply the selected preset without degradation
                    // (clean quality measurements). We reset the controller so that on
                    // re-enable the streak/level start over.
                    adaptiveController.reset()
                    AdaptiveController.Decision(
                        requested = inputs.user,
                        effective = inputs.user,
                        level = 0,
                        reason = null,
                    )
                }
            }.collect { decision ->
                adaptiveDecision.value = decision
                // applyUpscale on a prepared player = re-prepare,
                // so we poke the engine only on a real chain change.
                val userDriven = decision.requested != lastRequestedProfile
                lastRequestedProfile = decision.requested
                if (decision.effective != appliedProfile &&
                    liveChangeLimiter.allow(
                        live = engine.state.value.isLive,
                        userDriven = userDriven,
                        thermal = decision.reason is AdaptiveReason.Thermal,
                    )
                ) {
                    appliedProfile = decision.effective
                    engine.applyUpscale(decision.effective)
                }
            }
        }
    }

    private fun resolveUserProfile(selection: Selection, detection: ContentDetection): UpscaleProfile {
        if (selection.bypass) return BuiltInPresets.OFF
        selection.live?.let { return it.toProfile() }
        return when (val selectedId = selection.presetId) {
            AUTO_PRESET_ID -> BuiltInPresets.forContentClass(detection.contentClass)
            else -> BuiltInPresets.byId(selectedId) ?: userPresets.byId(selectedId) ?: BuiltInPresets.OFF
        }
    }

    /** A file-pinned preset takes priority over the global default; a broken pin is cleared. */
    private fun initialPresetId(): String {
        val pinned = pinnedPresets.presetIdFor(media.uri) ?: return settings.presetId.value
        if (isKnownPreset(pinned)) return pinned
        pinnedPresets.unpin(media.uri)
        return settings.presetId.value
    }

    private fun isKnownPreset(id: String): Boolean =
        id == AUTO_PRESET_ID || BuiltInPresets.byId(id) != null || userPresets.byId(id) != null

    internal fun applyPreset(id: String) {
        if (!isKnownPreset(id)) return
        // Choosing a preset ends the live-shader experiment.
        liveShader.value = null
        if (isPinned.value) pinnedPresets.pin(media.uri, id) else settings.setPresetId(id)
        selectedPresetId.value = id
    }

    /**
     * Applies a single shader right away, without saving a preset. Null returns
     * control to the selected preset. Values start at the shader's defaults;
     * [setShaderParam] moves them while playing.
     */
    internal fun applyShader(fileName: String?) {
        liveShader.value = fileName?.let { LiveShader(it) }
    }

    /** Live `//!PARAM` change; null restores that param's default. */
    internal fun setShaderParam(name: String, value: Float?) {
        liveShader.update { current ->
            if (current == null) {
                null
            } else {
                val params = if (value == null) current.params - name else current.params + (name to value)
                current.copy(params = params)
            }
        }
    }

    /** Unpinning does not touch the current choice — the global default returns on next open. */
    internal fun togglePinned() {
        if (isPinned.value) {
            pinnedPresets.unpin(media.uri)
        } else {
            pinnedPresets.pin(media.uri, selectedPresetId.value)
        }
    }

    /**
     * Entering/leaving PiP or rotating the player viewport: the Media3 videoEffects
     * GL pipeline is bound to the surface size at prepare time; after a window resize
     * the frame is drawn with the old geometry — so we restart the chain.
     */
    internal fun onPipModeChanged() {
        refreshMedia3OutputGeometry()
    }

    internal fun onViewportSizeChanged(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (width == viewportWidth && height == viewportHeight) return

        val hadViewport = viewportWidth > 0 && viewportHeight > 0
        viewportWidth = width
        viewportHeight = height

        if (hadViewport) {
            refreshMedia3OutputGeometry()
        }
    }

    private fun refreshMedia3OutputGeometry() {
        if (activeEngineType == EngineType.MEDIA3) {
            engine.applyUpscale(appliedProfile)
        }
    }

    private fun saveProgress(force: Boolean = false) {
        session.checkpoint(engine.state.value, force)?.let {
            history.record(media.uri, it.positionMs, it.durationMs)
        }
    }

    internal fun chooseResume(continueWatching: Boolean) {
        session.chooseResume(continueWatching)
        if (!continueWatching) history.clear(media.uri)
        resumePosition.value = null
        applyPendingResume()
    }

    private fun applyPendingResume() {
        session.takePendingSeek(engine.state.value)?.let { target ->
            if (engine.state.value.isSeekable) engine.seekTo(target)
            if (lifecycle.state == Lifecycle.State.RESUMED || isInPipNow()) engine.play()
        }
    }

    internal fun reopenLocalFile(uri: String, title: String) {
        onOutput(PlayerOutput.OpenVideo(uri, title, reselected = true))
    }

    internal fun playNext() { nextVideo.value?.let(::openAdjacent) }
    internal fun playPrevious() { previousVideo.value?.let(::openAdjacent) }
    internal fun setAutoPlayNext(enabled: Boolean) = history.setAutoPlayNext(enabled)

    /**
     * Skips an opening/ending chapter. An ending that runs to the end of the file goes straight
     * to the next video when autoplay would have opened it anyway.
     */
    internal fun skipSegment(segment: SkipSegment) {
        val duration = engine.state.value.durationMs
        if (segment.endMs >= duration - END_OF_MEDIA_SLACK_MS && autoPlayNext.value && nextVideo.value != null) {
            playNext()
        } else {
            engine.seekTo(segment.endMs)
        }
    }

    /** "+85 s" for files without chapters: the usual length of an anime opening. */
    internal fun skipOpeningLength() {
        val state = engine.state.value
        engine.seekTo((state.positionMs + SkipSegments.OPENING_JUMP_MS).coerceAtMost(state.durationMs))
    }

    internal fun setSubtitleAppearance(value: SubtitlePreferences) = settings.setSubtitlePreferences(value)

    internal fun setSubtitleDelay(delayMs: Int) {
        settings.setSubtitlePreferences(subtitlePreferences.value.copy(delayMs = delayMs.toLong()))
    }

    /** Global: the offset belongs to the headphones, not to one video. */
    internal fun setAudioDelay(delayMs: Int) = settings.setAudioDelayMs(delayMs)

    /** Stops the autoplay countdown; the card stays with a plain "Play" button. */
    internal fun cancelUpNext() {
        upNextCountdown?.cancel()
        upNext.update { it?.copy(secondsLeft = null) }
    }

    private fun startUpNextCountdown(next: VideoItem) {
        upNextCountdown?.cancel()
        upNextCountdown = scope.launch {
            for (seconds in (upNextCountdownMs / ONE_SECOND_MS).toInt() downTo 1) {
                upNext.value = UpNext(next, seconds)
                delay(ONE_SECOND_MS)
            }
            openAdjacent(next)
        }
    }

    private fun openAdjacent(video: VideoItem) {
        upNextCountdown?.cancel()
        saveProgress(force = true)
        onOutput(PlayerOutput.OpenVideo(video.uri, video.title))
    }

    /** Re-prepares after a network/server failure, keeping the current processing. */
    internal fun retry() = engine.retry()

    /** The next and previous videos and, on a server, the subtitle files that belong to this one. */
    private fun loadNeighbours() {
        scope.launch {
            val folder = networkMedia?.let { network.listOrEmpty(it.serverId, it.parentPath) }.orEmpty()
            val videos = if (networkMedia == null) mediaLibrary.scan() else folder.videosNextTo(networkMedia)
            nextVideo.value = nextVideoInFolder(videos, media.uri)
            previousVideo.value = previousVideoInFolder(videos, media.uri)
            if (networkMedia != null) {
                val language = subtitlePreferences.value.preferredLanguage
                engine.addExternalSubtitles(network.subtitlesFor(networkMedia, folder, language))
            }
        }
    }

    /** Adds a downloaded subtitle; returns whether the engine has switched to it. */
    public suspend fun attachSubtitle(uri: String, title: String): Boolean {
        val previous = engine.state.value.tracks.filter { it.external && it.selected }
        engine.addExternalSubtitle(ExternalSubtitle(uri = uri, title = title))
        return withTimeoutOrNull(ATTACH_TIMEOUT_MS) {
            engine.state.first { player -> player.tracks.any { it.external && it.selected && it !in previous } }
        } != null
    }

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
        engine.retry()
        if (session.awaitingChoice) engine.pause()
        if (isOnServer) loadNeighbours()
    }

    internal fun selectVideoQuality(qualityId: String?) = engine.selectVideoQuality(qualityId)

    internal fun seekToLiveEdge() = engine.seekToLiveEdge()

    /** Whether the current item is a network link (offers "copy link" on errors). */
    internal val isRemote: Boolean = StreamUrl.isRemote(media.uri)

    /** Read over the network, from a link or a saved server: there is no local file to look into. */
    internal val isStreamed: Boolean = isRemote || isOnServer

    /** Session-local bypass; adaptive/profile updates cannot turn processing back on. */
    internal fun retryWithoutProcessing() {
        processingDisabled.value = true
        adaptiveController.reset()
        healthTracker.reset()
        appliedProfile = BuiltInPresets.OFF
        engine.applyUpscale(BuiltInPresets.OFF)
        if (!session.awaitingChoice) engine.play()
    }

    private var muted = false
    private var lastSubtitleTrackId: String? = null

    internal fun toggleMute(): Boolean {
        muted = !muted
        engine.setMuted(muted)
        return muted
    }

    internal fun toggleSubtitles(): SubtitleToggleResult {
        val tracks = engine.state.value.tracks.filter { it.type == TrackType.SUBTITLE }
        val selected = tracks.firstOrNull { it.selected }
        if (selected != null) {
            lastSubtitleTrackId = selected.id
            engine.selectTrack(TrackSelection(null, TrackType.SUBTITLE))
            return SubtitleToggleResult.DISABLED
        }
        val track = subtitleToEnable(tracks, lastSubtitleTrackId, subtitlePreferences.value.preferredLanguage)
            ?: return SubtitleToggleResult.UNAVAILABLE
        engine.selectTrack(TrackSelection(track.id, TrackType.SUBTITLE))
        return SubtitleToggleResult.ENABLED
    }

    internal fun selectTrack(selection: TrackSelection) {
        if (selection.type == TrackType.SUBTITLE) {
            val tracks = engine.state.value.tracks.filter { it.type == TrackType.SUBTITLE }
            val track = tracks.firstOrNull { it.id == selection.trackId }
            lastSubtitleTrackId = track?.id ?: tracks.firstOrNull { it.selected }?.id ?: lastSubtitleTrackId
            val language = track?.language
            if (!language.isNullOrBlank()) {
                val preferences = subtitlePreferences.value.copy(preferredLanguage = language)
                engine.setSubtitlePreferences(preferences)
                settings.setSubtitlePreferences(preferences)
            }
        }
        engine.selectTrack(selection)
    }

    internal fun toggleDebugOverlay() = settings.setDebugOverlay(!settings.debugOverlay.value)

    internal fun onBack() = onOutput(PlayerOutput.Finished)

    internal fun lockScreen() = screenLock.lock()

    internal fun unlockScreen() = screenLock.unlock()

    internal fun onLockedInput() = screenLock.onBlockedInput()

    internal companion object {
        private const val MIN_VIEWING_MS = 120_000L
        private const val END_OF_MEDIA_SLACK_MS = 1_000L
        private const val ONE_SECOND_MS = 1_000L
        private const val ATTACH_TIMEOUT_MS = 5_000L
        const val AUTO_PRESET_ID = "auto"

        /** A pseudo-preset: the real chain is chosen by content class (core-detect). */
        val AUTO_PRESET = UpscaleProfile(
            id = AUTO_PRESET_ID,
            name = "Auto",
            description = "The preset is chosen by content class",
            builtIn = true,
        )
    }
}

/** A snapshot of the adaptive loop's inputs — to combine with the adaptiveEnabled toggle. */
private data class AdaptiveInputs(
    internal val user: UpscaleProfile,
    internal val device: DeviceStatus,
    internal val health: PlaybackHealth,
)

/**
 * A shader applied straight from the player: one-file chain plus the
 * `//!PARAM` values being tuned. It never reaches the preset store — closing
 * the player forgets it.
 */
internal data class LiveShader(
    internal val fileName: String,
    internal val params: Map<String, Float> = emptyMap(),
) {
    internal fun toProfile(): UpscaleProfile = UpscaleProfile(
        id = "live-$fileName",
        name = BundledShaders.byFileName(fileName)?.displayName ?: fileName,
        shaderChain = listOf(fileName),
        shaderParams = if (params.isEmpty()) emptyMap() else mapOf(fileName to params),
    )
}

/** The next video in the folder, offered when the current one ends. */
internal data class UpNext(
    val video: VideoItem,
    /** Seconds until autoplay opens it; null when it waits for a tap. */
    val secondsLeft: Int?,
)

internal enum class SubtitleToggleResult {
    ENABLED,
    DISABLED,
    UNAVAILABLE,
}

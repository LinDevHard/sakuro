package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.ui.SubtitleView
import com.google.common.util.concurrent.ListenableFuture
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.RemoteMediaReader
import com.rinwave.sakuro.core.model.StreamHeaders
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackError
import com.rinwave.sakuro.core.player.PlaybackErrorKind
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SurfaceVideoOutput
import com.rinwave.sakuro.core.player.TrackSelection
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.kt.withAssSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Media3/ExoPlayer implementation of [PlayerEngine].
 *
 * Upscaling is applied through `setVideoEffects()` using the effect list produced
 * by [UpscaleEffectChain]. Media3 only applies a changed effect chain after
 * preparation, so live preset changes re-prepare the current item while preserving
 * playback position and play/pause state. A change of `DYNAMIC` shader params alone
 * reaches the running effects directly.
 *
 * Network streams (HLS, DASH, progressive http(s)) share the same pipeline. Transient load
 * failures are retried inside Media3 by [StreamLoadErrorPolicy]; a player-level failure on a
 * remote item is then retried with backoff (waiting for connectivity first), and only after
 * that surfaces as a classified [PlaybackError]. Protected content is reported as
 * [PlaybackErrorKind.DRM] — Sakuro configures no DRM sessions.
 */
@OptIn(UnstableApi::class)
class Media3PlayerEngine(
    context: Context,
    /** Render ASS/SSA with libass (fonts, positioning, karaoke, effects) instead of Media3's subset. */
    assSubtitles: Boolean = false,
    /** Reads files on saved network servers; null leaves them unplayable. */
    remoteMedia: RemoteMediaReader? = null,
    /** Decode audio with FFmpeg even where the platform has its own decoder. */
    preferSoftwareAudio: Boolean = false,
) : PlayerEngine, SurfaceVideoOutput {

    private val appContext: Context = context.applicationContext

    private val delays = TrackDelays()
    private val network = NetworkAvailability(appContext)

    /**
     * The current item is (or was, before an event stream ended) live. Read on loader threads
     * to keep live segments out of the cache, so it is updated from the timeline at once.
     */
    @Volatile
    private var liveStream = false

    /** Per-item request headers (User-Agent/Referer/Cookie from the link dialog); read per request. */
    @Volatile
    private var requestHeaders: Map<String, String> = emptyMap()

    private val streamNetwork = StreamNetwork.get(appContext)

    /**
     * libass in overlay mode: subtitles are drawn by a view above the video, so they stay out of
     * the upscale effect chain (Media3's effect-based ASS modes would replace our effects).
     */
    @androidx.annotation.VisibleForTesting
    internal val assHandler: AssHandler? = createAssHandler(requested = assSubtitles)

    private val hevcFallback = HevcFallback()
    val player: ExoPlayer = buildPlayer(
        context = context,
        dataSources = streamNetwork.dataSourceFactory(
            headers = { requestHeaders },
            cacheAllowed = { !liveStream },
            remoteMedia = remoteMedia,
        ),
        delays = delays,
        assHandler = assHandler,
        hevcFallback = hevcFallback,
        preferSoftwareAudio = preferSoftwareAudio,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val state: StateFlow<PlayerState>
        field = MutableStateFlow(PlayerState())

    val sourceAspectRatio: StateFlow<Float>
        field = MutableStateFlow(0f)

    /**
     * Source frame rate (0 when unknown), for the surface renderer's display-rate matching.
     * Media3's own frame-rate hint is off: with video effects the output surface is the
     * effect graph's, so the renderer sets the rate on the visible surface itself.
     */
    val videoFrameRate: StateFlow<Float>
        field = MutableStateFlow(0f)

    /** What the media session sees: [player] plus previous/next for the folder queue. */
    private val sessionPlayer = QueueNavigationPlayer(player)

    private var currentMedia: MediaSource? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var inBackground = false

    /** A chain change arrived while hidden; rebuilt (re-prepared) on return to the foreground. */
    private var effectsPendingForForeground = false
    private var selectedQualityId: String? = null

    private val live = LiveWindow(player)
    private val chain = UpscaleChain(appContext, player, state, scope)
    private val stats = PlaybackStats(player, chain, live)
    private val subtitles = SubtitleTracks(
        context = appContext,
        player = player,
        assHandler = assHandler,
        delays = delays,
        remoteMedia = remoteMedia,
        scope = scope,
        currentMedia = { currentMedia },
        reopenAt = ::setMediaItemAt,
        select = ::selectTrack,
    )
    private val recovery = PlaybackRecovery(
        player = player,
        state = state,
        network = network,
        live = live,
        hevcFallback = hevcFallback,
        scope = scope,
        isLive = { liveStream },
        reopenAt = ::setMediaItemAt,
    )

    private val listener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (player.isCurrentMediaItemLive) liveStream = true
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) recovery.onReady()
            // An event stream that published its end (EXT-X-ENDLIST) stops being "live" and ends.
            if (playbackState == Player.STATE_ENDED && liveStream) {
                state.update { it.copy(liveEnded = true) }
            }
            state.update {
                // IDLE after a failure must not hide the error or a pending reconnect.
                if (playbackState == Player.STATE_IDLE && (it.error != null || it.reconnectAttempt > 0)) {
                    it
                } else if (playbackState == Player.STATE_READY) {
                    it.copy(status = PlaybackStatus.READY, reconnectAttempt = 0, waitingForNetwork = false)
                } else {
                    it.copy(status = mapStatus(playbackState))
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            state.update { it.copy(positionMs = newPosition.positionMs.coerceAtLeast(0)) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            // VideoSize may describe the processed output. Only decoded format sizes
            // can drive source-relative scaling without causing a rebuild feedback loop.
            val format = player.videoFormat
            if (format != null && format.width > 0 && format.height > 0) {
                onSourceSizeKnown(format.width, format.height)
            }
        }

        override fun onSurfaceSizeChanged(width: Int, height: Int) = chain.onSurfaceSizeChanged(width, height)

        override fun onPlayerError(error: PlaybackException) {
            recovery.onError(error, currentMedia)
        }

        override fun onTracksChanged(tracks: Tracks) {
            state.update { it.copy(tracks = mapTracks(tracks), chapters = containerChapters(tracks)) }
            subtitles.onTracksChanged(tracks)
            if (checkPlayableTracks(tracks)) {
                updateAdaptiveSourceSize(tracks)
                updateQualities(tracks)
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            state.update { it.copy(speed = playbackParameters.speed) }
        }
    }

    init {
        assHandler?.init(player)
        player.videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        player.addListener(listener)
        player.addAnalyticsListener(stats)
        scope.launch {
            while (isActive) {
                state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0),
                        durationMs = player.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0L,
                        bufferedMs = player.bufferedPosition.coerceAtLeast(0),
                        isLive = player.isCurrentMediaItemLive,
                        liveBehindMs = live.behindMs(),
                        liveWindowStartEpochMs = live.startEpochMs(),
                        isSeekable = player.isCurrentMediaItemSeekable || player.playbackState == Player.STATE_IDLE,
                        playingQualityId = player.playingQualityId(player.videoFormat, it.videoQualities),
                    )
                }
                // With active video effects, Media3 may not always dispatch
                // onVideoSizeChanged, so poll the current video format as a fallback.
                val format = player.videoFormat
                if (format != null && format.width > 0 && format.height > 0) {
                    onSourceSizeKnown(format.width, format.height)
                }
                if (format != null && format.width > 0 && format.height > 0) {
                    val ratio = format.width * format.pixelWidthHeightRatio / format.height
                    sourceAspectRatio.value = if (format.rotationDegrees % 180 == 0) ratio else 1f / ratio
                }
                videoFrameRate.value = format?.frameRate?.takeIf { it > 0f } ?: 0f
                delay(POSITION_POLL_MS)
            }
        }
    }

    private fun onSourceSizeKnown(width: Int, height: Int) {
        val changed = state.value.videoWidth != width || state.value.videoHeight != height
        if (changed) {
            state.update { it.copy(videoWidth = width, videoHeight = height) }
        }
        // Rebuild both the first unknown-size chain and chains for a changed source. Live streams
        // keep their first chain: a rebuild re-prepares (seconds of rebuffer, a jump in the
        // window), and ad breaks or discontinuities can change the resolution again and again.
        // The chain's Presentation scales any input to its target, so it still renders correctly.
        if (liveStream && chain.hasKnownSize) return
        if (chain.needsRebuild(height)) {
            rebuildUpscale()
        }
    }

    override val debugStats: Flow<DebugStats> = flow {
        while (currentCoroutineContext().isActive) {
            emit(stats.snapshot(state.value.videoWidth, state.value.videoHeight))
            delay(500)
        }
    }

    override fun load(media: MediaSource) {
        hevcFallback.reset()
        currentMedia = media
        subtitles.clear()
        stats.reset()
        chain.adaptiveSourceSize = null
        selectedQualityId = null
        effectsPendingForForeground = false
        liveStream = false
        // Network items hold a Wi‑Fi lock while playing so a screen-off background stream does
        // not lose the radio; local files only need the CPU awake.
        player.setWakeMode(if (StreamUrl.usesNetwork(media.uri)) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
        requestHeaders = if (StreamUrl.isRemote(media.uri)) StreamHeaders.sanitize(media.headers) else emptyMap()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .build()
        recovery.reset()
        sourceAspectRatio.value = 0f
        state.update {
            it.copy(
                status = PlaybackStatus.BUFFERING,
                errorMessage = null,
                error = null,
                videoWidth = 0,
                videoHeight = 0,
                isLive = false,
                liveBehindMs = 0L,
                liveEnded = false,
                liveWindowStartEpochMs = null,
                videoQualities = emptyList(),
                selectedQualityId = null,
                chapters = emptyList(),
                playingQualityId = null,
            )
        }
        chain.install()
        player.setMediaItem(media.toMediaItem(subtitles.configurations()))
        player.prepare()
        player.playWhenReady = true
    }

    override fun play() {
        when {
            player.playbackState == Player.STATE_ENDED -> {
                state.update { it.copy(liveEnded = false) }
                player.seekTo(0)
            }
            // A live stream without a DVR window cannot resume where it paused: the data is
            // gone. Resume at the live edge instead of waiting for a BEHIND_LIVE_WINDOW error.
            player.isCurrentMediaItemLive && !player.isCurrentMediaItemSeekable -> player.seekToDefaultPosition()
        }
        player.play()
    }

    override fun pause() {
        player.pause()
    }

    override fun setMuted(muted: Boolean) {
        if (muted) player.mute() else player.unmute()
    }

    override fun seekTo(positionMs: Long) {
        if (player.isCurrentMediaItemLive) {
            if (!player.isCurrentMediaItemSeekable) return
            // Inside the DVR window only; past its end is the live edge.
            val windowEnd = player.duration.takeIf { it != C.TIME_UNSET } ?: return
            if (positionMs >= windowEnd) {
                player.seekToDefaultPosition()
                return
            }
            player.seekTo(positionMs.coerceAtLeast(0))
            return
        }
        player.seekTo(positionMs)
    }

    /**
     * Live streams keep Media3's own speed control, which nudges the speed (about ±3%) to hold
     * the target latency; a fixed user speed would fight it and drift off the edge.
     */
    override fun setSpeed(speed: Float) {
        if (player.isCurrentMediaItemLive) return
        player.setPlaybackSpeed(speed)
    }

    /** Adds the libass overlay to the player view's subtitle layer (no-op when libass is off). */
    fun attachAssOverlay(subtitleView: SubtitleView) {
        assHandler?.let(subtitleView::withAssSupport)
    }

    override fun setQueueNavigation(previous: (() -> Unit)?, next: (() -> Unit)?) {
        sessionPlayer.setNavigation(previous, next)
    }

    override fun attachMediaSession() {
        PlaybackSessionRegistry.publish(sessionPlayer)
        // Created by autoplay while the app is hidden: start audio-only like the previous engine.
        if (PlaybackSessionRegistry.uiInBackground) setBackground(true)
        if (controllerFuture == null) controllerFuture = SakuroPlaybackService.connect(appContext)
    }

    /**
     * Media3's advice for audio-only background playback: drop the video renderer, so nothing
     * is decoded and the upscale chain gets no frames (no GPU work). The chain itself and any
     * pinned quality override stay in the player and apply again when video is re-enabled.
     */
    override fun setBackground(background: Boolean) {
        PlaybackSessionRegistry.uiInBackground = background
        if (background == inBackground) return
        inBackground = background
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, background)
            .build()
        if (!background && effectsPendingForForeground) {
            effectsPendingForForeground = false
            rebuildUpscale()
        }
    }

    override fun selectVideoQuality(qualityId: String?) {
        val builder = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        val target = qualityId?.let(::parseTrackId)
        if (target != null) {
            val group = player.currentTracks.groups.getOrNull(target.first) ?: return
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, target.second))
        }
        selectedQualityId = qualityId.takeIf { target != null }
        player.trackSelectionParameters = builder.build()
        state.update { it.copy(selectedQualityId = selectedQualityId) }
    }

    private var scrubbing = false

    /**
     * Media3 1.8+ scrubbing mode: decode-only frames and dynamic scheduling make rapid seeks
     * show frames while the finger moves. Local files only — on a network stream every preview
     * seek would request new segments.
     */
    override fun setScrubbing(scrubbing: Boolean) {
        val enabled = scrubbing && currentMedia?.let { !StreamUrl.usesNetwork(it.uri) } == true && !inBackground
        if (enabled == this.scrubbing) return
        this.scrubbing = enabled
        player.setScrubbingModeEnabled(enabled)
    }

    override fun scrubTo(positionMs: Long) {
        if (scrubbing) player.seekTo(positionMs.coerceAtLeast(0))
    }

    override fun seekToLiveEdge() {
        if (!player.isCurrentMediaItemLive) return
        player.seekToDefaultPosition()
        player.play()
    }

    private fun updateQualities(tracks: Tracks) {
        val qualities = videoQualities(tracks)
        // A pinned variant that vanished (new item, re-prepare with another manifest) means Auto.
        if (selectedQualityId != null && qualities.none { it.id == selectedQualityId }) selectedQualityId = null
        state.update { it.copy(videoQualities = qualities, selectedQualityId = selectedQualityId) }
    }

    override fun retry() {
        if (currentMedia == null) return
        recovery.reset()
        state.update { it.copy(status = PlaybackStatus.BUFFERING, error = null, errorMessage = null) }
        if (player.mediaItemCount == 0) {
            currentMedia?.let(::load)
            return
        }
        player.prepare()
        player.playWhenReady = true
    }

    /** Returns false when playback was stopped because nothing in the item can play. */
    private fun checkPlayableTracks(tracks: Tracks): Boolean {
        val media = currentMedia ?: return true
        val reason = unplayableReason(tracks, remote = StreamUrl.isRemote(media.uri)) ?: return true
        player.stop()
        recovery.fail(reason)
        return false
    }

    private fun updateAdaptiveSourceSize(tracks: Tracks) {
        val size = bestVariantSize(tracks)
        if (size == chain.adaptiveSourceSize) return
        chain.adaptiveSourceSize = size
        if (size != null && chain.needsRebuild(size.second)) rebuildUpscale()
    }

    override fun selectTrack(track: TrackSelection) {
        val trackType = track.toMedia3TrackType()
        val trackId = track.trackId
        if (trackId == null) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(trackType)
                .setTrackTypeDisabled(trackType, true)
                .build()
            return
        }
        val (groupIndex, trackIndex) = parseTrackId(trackId) ?: return
        val group = player.currentTracks.groups.getOrNull(groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .build()
    }

    override fun addExternalSubtitles(subtitles: List<ExternalSubtitle>) = this.subtitles.add(subtitles)

    override fun setAudioDelay(delayMs: Int) {
        delays.audioUs = delayMs * US_PER_MS
    }

    override fun setSubtitlePreferences(preferences: SubtitlePreferences) = subtitles.setPreferences(preferences)

    override fun applyUpscale(profile: UpscaleProfile) {
        // A stopped or failed player needs the re-prepare anyway.
        val running = player.playbackState != Player.STATE_IDLE && state.value.error == null
        if (running && chain.updateParams(profile)) {
            state.update { it.copy(activeUpscaleProfileId = profile.id) }
            return
        }
        chain.profile = profile
        rebuildUpscale()
    }

    /** Builds the chain of the current profile anew and re-prepares the current item with it. */
    private fun rebuildUpscale() {
        state.update { it.copy(activeUpscaleProfileId = chain.profile.id, errorMessage = null) }
        if (player.playbackState == Player.STATE_IDLE && currentMedia == null) {
            chain.install()
            return
        }
        // Media3 applies changed effects on prepare, so rebuild around the current item.
        val media = currentMedia ?: return
        // Hidden: no frame reaches the chain, and a re-prepare would cut the audio. Defer it.
        if (inBackground) {
            effectsPendingForForeground = true
            return
        }
        val resumePosition = player.currentPosition
        val wasPlaying = player.playWhenReady
        // Re-preparing doubles as a retry (e.g. "retry without processing" after a failure).
        recovery.cancelPending()
        if (state.value.error != null) {
            state.update { it.copy(status = PlaybackStatus.BUFFERING, error = null) }
        }
        chain.flushFrames(resumePosition)
        player.stop()
        chain.install()
        setMediaItemAt(media, resumePosition)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    /** Live items restart at the live edge; a stale position would land outside the window. */
    private fun setMediaItemAt(media: MediaSource, positionMs: Long) {
        if (player.isCurrentMediaItemLive) {
            // At the edge: rejoin the edge. Back in a DVR window: keep the window position (the
            // window moves a little during the re-prepare; a position that fell out is caught
            // by the BEHIND_LIVE_WINDOW recovery).
            if (live.watchingDvr()) {
                player.setMediaItem(media.toMediaItem(subtitles.configurations()), positionMs.coerceAtLeast(0))
            } else {
                player.setMediaItem(media.toMediaItem(subtitles.configurations()))
            }
        } else {
            player.setMediaItem(media.toMediaItem(subtitles.configurations()), positionMs.coerceAtLeast(0))
        }
    }

    override fun setUpscaleCompare(split: Float) = chain.setCompareSplit(split)

    override fun setUpscaleDisplayLimit(enabled: Boolean) {
        if (enabled == chain.displayLimitEnabled) return
        chain.displayLimitEnabled = enabled
        rebuildUpscale()
    }

    override fun release() {
        streamNetwork.saveBandwidthEstimate()
        scope.cancel()
        network.release()
        PlaybackSessionRegistry.withdraw(sessionPlayer)
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        assHandler?.release()
        player.release()
    }

    // SurfaceVideoOutput: raw-surface binding for the benchmark; playback uses PlayerView.
    override fun attachSurface(holder: SurfaceHolder) = player.setVideoSurfaceHolder(holder)

    override fun resizeSurface(width: Int, height: Int) = Unit

    override fun detachSurface() = player.clearVideoSurface()

    private fun mapStatus(playbackState: Int): PlaybackStatus = when (playbackState) {
        Player.STATE_IDLE -> PlaybackStatus.IDLE
        Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
        Player.STATE_READY -> PlaybackStatus.READY
        Player.STATE_ENDED -> PlaybackStatus.ENDED
        else -> PlaybackStatus.IDLE
    }

    private companion object {
        const val POSITION_POLL_MS = 250L
        const val US_PER_MS = 1000L
    }
}

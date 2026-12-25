package com.rinwave.sakuro.engine.mpv

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.Surface
import android.view.SurfaceHolder
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.model.describe
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackError
import com.rinwave.sakuro.core.player.PlaybackErrorKind
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SurfaceVideoOutput
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import java.util.concurrent.atomic.AtomicReference

/** Frame scaling mode for mpv; the UI maps its ScaleMode here (pinch gesture, docs/product/features.md §3.1). */
enum class MpvScaleMode { FIT, FILL, ZOOM }

/**
 * Engine #2 (docs/architecture.md §2): libmpv via a prebuilt JNI wrapper
 * `dev.jdtech.mpv:libmpv` (Findroid's libmpv-android fork).
 *
 * Differences from Media3: rendering goes to a plain [Surface] (not PlayerView), upscale
 * presets are applied on the fly via mpv properties without re-prepare, `content://` URIs
 * are opened through a file descriptor (`fd://`) — libmpv has no access
 * to the ContentResolver.
 */
class MpvPlayerEngine(private val context: Context) : PlayerEngine, SurfaceVideoOutput {

    private val mpv: MPVLib = checkNotNull(MPVLib.create(context)) { "MPVLib.create() returned null" }
    private val shaderStore = MpvShaderStore(context)
    private val chainStore = MpvChainStore(context)
    private val gate = ReleaseGate()

    override val state: StateFlow<PlayerState>
        field = MutableStateFlow(PlayerState())

    /** Also read by [buildStats] off the main thread. */
    @Volatile
    private var currentProfile: UpscaleProfile = BuiltInPresets.OFF

    // The Surface appears after load(): a deferred loadfile waits for attachSurface().
    private var surfaceAttached = false
    private val pendingLoad = PendingMpvLoad()
    private var currentMedia: MediaSource? = null

    // loadfile queues playback. Keep fd:// handles until the native player has stopped using them.
    private val videoDescriptors = mutableListOf<ParcelFileDescriptor>()

    // Written by mpv's event thread and by load() on the main thread.
    private val flags = AtomicReference(MpvPlaybackFlags())

    // The `vf` entry currently forcing the matrix of an untagged stream (MpvColorMatrix.kt).
    private var colorMatrixFilter: String? = null

    private val observer = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    if (gate.isReleased) return
                    val seekable = mpv.getPropertyBoolean("seekable") == true &&
                        mpv.getPropertyBoolean("partially-seekable") != true
                    state.update { it.copy(isSeekable = seekable) }
                    updateFlags { it.copy(fileLoaded = true) }
                }
            }
        }

        // libmpv 1.1.0 delivers END_FILE only here, with the reason and mpv's error code.
        override fun eventEndFile(reason: Int, error: Int) = onEndFile(reason, error)

        // track-list and chapter-list are observed without a value (MPV_FORMAT_NONE) and
        // re-read as strings: mpv returns them as JSON.
        override fun eventProperty(property: String) {
            if (gate.isReleased) return
            when (property) {
                "track-list" -> {
                    val json = mpv.getPropertyString("track-list") ?: return
                    state.update { it.copy(tracks = parseMpvTrackList(json)) }
                }
                "chapter-list" -> {
                    val json = mpv.getPropertyString("chapter-list") ?: return
                    state.update { it.copy(chapters = parseMpvChapterList(json)) }
                }

                "video-dec-params" -> updateColorMatrixFilter()
            }
        }

        override fun eventProperty(property: String, value: Long) {
            when (property) {
                "video-params/w" -> state.update { it.copy(videoWidth = value.toInt()) }
                "video-params/h" -> state.update { it.copy(videoHeight = value.toInt()) }
            }
        }

        override fun eventProperty(property: String, value: Double) {
            when (property) {
                "time-pos" -> state.update { it.copy(positionMs = value.toMillis()) }
                "duration" -> state.update { it.copy(durationMs = value.toMillis()) }
                "demuxer-cache-time" -> state.update { it.copy(bufferedMs = value.toMillis()) }
                "speed" -> state.update { it.copy(speed = value.toFloat()) }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            when (property) {
                "pause" -> updateFlags { it.copy(paused = value) }
                "paused-for-cache" -> updateFlags { it.copy(pausedForCache = value) }
                "eof-reached" -> updateFlags { it.copy(eofReached = value) }
            }
        }

        override fun eventProperty(property: String, value: String) = Unit
    }

    init {
        // Options before init(): GL rendering to an Android surface + hardware decode.
        mpv.setOptionString("vo", "gpu")
        mpv.setOptionString("gpu-context", "android")
        mpv.setOptionString("opengl-es", "yes")
        // -copy: frames are copied out of the decoder and drawn by mpv's GL pipeline
        // (plain hwdec=mediacodec renders around GL — shaders/scalers do not work).
        // On the emulator the goldfish decoder does not hand frames to the ffmpeg bridge and hangs the core
        // (even property reads freeze) — there we decode in software.
        mpv.setOptionString("hwdec", if (isEmulator()) "no" else "mediacodec-copy")
        mpv.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
        mpv.setOptionString("ao", "audiotrack")
        // On EOF the file is not unloaded — we catch the end via eof-reached (status ENDED).
        mpv.setOptionString("keep-open", "always")
        mpv.setOptionString("force-window", "no")
        mpv.setOptionString("idle", "yes")
        mpv.setOptionString("cache", "yes")
        mpv.setOptionString("demuxer-max-bytes", "32MiB")
        mpv.setOptionString("demuxer-max-back-bytes", "32MiB")
        mpv.setOptionString("save-position-on-quit", "no")
        mpv.init()
        mpv.addObserver(observer)
        mpv.observeProperty("track-list", MPVLib.MpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty("chapter-list", MPVLib.MpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty("video-dec-params", MPVLib.MpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty("video-params/w", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        mpv.observeProperty("video-params/h", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        mpv.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        mpv.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        mpv.observeProperty("demuxer-cache-time", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        mpv.observeProperty("speed", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        mpv.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        mpv.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        mpv.observeProperty("eof-reached", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
    }

    // Property polling — off the main thread: getProperty waits on mpv's core lock, which
    // can be held for a long time during (re)initialization of the VO.
    override val debugStats: Flow<DebugStats> = flow {
        while (currentCoroutineContext().isActive) {
            emit(buildStats())
            delay(STATS_POLL_MS)
        }
    }.flowOn(Dispatchers.Default)

    override fun load(media: MediaSource) {
        if (gate.isReleased) return
        currentMedia = media
        state.update {
            it.copy(
                isSeekable = true,
                positionMs = 0,
                durationMs = 0,
                bufferedMs = 0,
                tracks = emptyList(),
            )
        }
        open(media, startMs = 0)
    }

    /** After an error mpv has unloaded the file, so it is opened again where it stopped. */
    override fun retry() {
        val media = currentMedia ?: return
        if (!gate.isReleased) open(media, startMs = state.value.positionMs)
    }

    private fun open(media: MediaSource, startMs: Long) {
        updateFlags { it.copy(fileLoaded = false, eofReached = false) }
        state.update { it.copy(status = PlaybackStatus.BUFFERING, errorMessage = null, error = null) }
        mpv.setPropertyString("start", mpvStart(startMs))
        applyUpscaleProperties()
        setColorMatrixFilter(null)
        // Resolve content URIs only after a Surface is ready, when mpv can accept loadfile.
        if (surfaceAttached) {
            loadFile(media.uri)
        } else {
            pendingLoad.replace(media.uri)
        }
        mpv.setPropertyBoolean("pause", false)
    }

    override fun play() {
        if (gate.isReleased) return
        if (state.value.status == PlaybackStatus.ENDED) {
            seekTo(0)
        }
        mpv.setPropertyBoolean("pause", false)
    }

    override fun pause() {
        if (gate.isReleased) return
        mpv.setPropertyBoolean("pause", true)
    }

    override fun setMuted(muted: Boolean) {
        if (!gate.isReleased) mpv.setPropertyBoolean("mute", muted)
    }

    override fun seekTo(positionMs: Long) {
        if (gate.isReleased || !state.value.isSeekable) return
        mpv.command(arrayOf("seek", (positionMs / MS_IN_SECOND).toString(), "absolute"))
    }

    /**
     * Frame-exact seeks (`hr-seek`) for capture/benchmark flows, where both
     * engines must land on the same frame; the default keyframe seeking is
     * kept for interactive scrubbing.
     */
    fun setExactSeeking(enabled: Boolean) {
        if (gate.isReleased) return
        mpv.setPropertyString("hr-seek", if (enabled) "yes" else "default")
    }

    override fun setSpeed(speed: Float) {
        if (gate.isReleased) return
        mpv.setPropertyDouble("speed", speed.toDouble())
    }

    override fun setSubtitlePreferences(preferences: SubtitlePreferences) {
        if (!gate.isReleased) mpv.setPropertyDouble("sub-delay", preferences.normalized().delayMs / MS_IN_SECOND)
    }

    // mpv's audio-delay has the same sign: positive delays the sound.
    override fun setAudioDelay(delayMs: Int) {
        if (gate.isReleased) return
        mpv.setPropertyDouble("audio-delay", delayMs / MS_IN_SECOND)
    }

    override fun selectTrack(track: TrackSelection) {
        if (gate.isReleased) return
        val property = when (track.type) {
            TrackType.VIDEO -> "vid"
            TrackType.AUDIO -> "aid"
            TrackType.SUBTITLE -> "sid"
        }
        val id = track.trackId?.toIntOrNull()
        if (id == null) {
            mpv.setPropertyString(property, "no")
        } else {
            mpv.setPropertyInt(property, id)
        }
    }

    override fun addExternalSubtitles(subtitles: List<ExternalSubtitle>) {
        if (gate.isReleased) return
        subtitles.forEachIndexed { index, subtitle ->
            runCatching {
                withPlayableUri(subtitle.uri) { target ->
                    mpv.command(arrayOf("sub-add", target, if (index == 0) "select" else "auto", subtitle.title))
                }
            }
        }
    }

    override fun applyUpscale(profile: UpscaleProfile) {
        currentProfile = profile
        state.update { it.copy(activeUpscaleProfileId = profile.id) }
        applyUpscaleProperties()
    }

    override fun release() {
        if (!gate.release()) return
        pendingLoad.clear()
        mpv.removeObserver(observer)
        try {
            mpv.destroy()
        } finally {
            videoDescriptors.forEach { runCatching { it.close() } }
            videoDescriptors.clear()
        }
    }

    // --- Surface binding (SurfaceVideoOutput; used by the mpv renderer and the bench) ---

    override fun attachSurface(holder: SurfaceHolder) = attachSurface(holder.surface)

    override fun prepareForCapture() = setExactSeeking(true)

    fun attachSurface(surface: Surface) {
        if (gate.isReleased) return
        mpv.attachSurface(surface)
        mpv.setOptionString("force-window", "yes")
        surfaceAttached = true
        val pending = pendingLoad.take()
        if (pending != null) {
            loadFile(pending)
        } else {
            // The surface returned to an already-loaded file (for example, after a window change).
            mpv.setPropertyString("vo", "gpu")
            redrawIfPaused()
        }
    }

    override fun resizeSurface(width: Int, height: Int) {
        if (gate.isReleased) return
        mpv.setPropertyString("android-surface-size", "${width}x$height")
        // Entering/leaving PiP does not recreate the surface, only resizes it;
        // while paused, the VO stays black after a resize until the frame is redrawn.
        redrawIfPaused()
    }

    /** Refresh-seek: an exact relative seek by 0 redraws the current frame while paused. */
    private fun redrawIfPaused() {
        if (flags.get().fileLoaded && !state.value.isPlaying) {
            mpv.command(arrayOf("seek", "0", "exact"))
        }
    }

    override fun detachSurface() {
        if (gate.isReleased) return
        surfaceAttached = false
        mpv.setPropertyString("vo", "null")
        mpv.setOptionString("force-window", "no")
        mpv.detachSurface()
    }

    fun setScaleMode(mode: MpvScaleMode) {
        if (gate.isReleased) return
        when (mode) {
            MpvScaleMode.FIT -> {
                mpv.setPropertyString("keepaspect", "yes")
                mpv.setPropertyDouble("panscan", 0.0)
            }

            MpvScaleMode.FILL -> {
                mpv.setPropertyString("keepaspect", "no")
                mpv.setPropertyDouble("panscan", 0.0)
            }

            MpvScaleMode.ZOOM -> {
                mpv.setPropertyString("keepaspect", "yes")
                mpv.setPropertyDouble("panscan", 1.0)
            }
        }
    }

    // --- Internal ---

    /**
     * Changes the mpv flags and publishes the status they add up to. The flags are read inside the
     * state update, so of two racing threads the last one to publish always sees the newest flags.
     */
    private fun updateFlags(change: (MpvPlaybackFlags) -> MpvPlaybackFlags) {
        flags.updateAndGet(change)
        state.update { flags.get().applyTo(it) }
    }

    /**
     * END_FILE with keep-open=always only arrives on stop, file replacement or an error.
     * An error reason (or an end before the file ever loaded) is reported with mpv's code.
     */
    private fun onEndFile(reason: Int, error: Int) {
        val failed = reason == MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR || !flags.get().fileLoaded
        if (failed && reason != MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_STOP) {
            updateFlags { it.copy(fileLoaded = false) }
            state.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    errorMessage = "MPV_END_FILE_ERROR $error",
                    error = PlaybackError(mpvErrorKind(error), "MPV_ERROR_$error"),
                )
            }
        } else {
            updateFlags { it.copy(fileLoaded = false) }
            state.update { it.copy(status = PlaybackStatus.IDLE, isPlaying = false) }
        }
    }

    private fun loadFile(uri: String) {
        if (!uri.startsWith("content://")) {
            mpv.command(arrayOf("loadfile", uri))
            return
        }
        runCatching {
            val descriptor = checkNotNull(context.contentResolver.openFileDescriptor(Uri.parse(uri), "r"))
            videoDescriptors.add(descriptor)
            runCatching { mpv.command(arrayOf("loadfile", "fd://${descriptor.fd}")) }.onFailure {
                videoDescriptors.remove(descriptor)
                runCatching { descriptor.close() }
            }.getOrThrow()
        }.onFailure {
            state.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    isPlaying = false,
                    errorMessage = "Failed to open the file",
                    error = PlaybackError(PlaybackErrorKind.SOURCE, "MPV_FILE_OPEN_FAILED"),
                )
            }
        }
    }

    /** Used by the synchronous sub-add command. mpv closes fdclose:// subtitle streams. */
    private fun withPlayableUri(uri: String, submit: (String) -> Unit) {
        if (!uri.startsWith("content://")) {
            submit(uri)
            return
        }
        val fd = checkNotNull(context.contentResolver.openFileDescriptor(Uri.parse(uri), "r"))
            .use { it.detachFd() }
        runCatching { submit("fdclose://$fd") }.onFailure {
            runCatching { ParcelFileDescriptor.adoptFd(fd).close() }
        }.getOrThrow()
    }

    /**
     * Makes untagged streams use the same YUV→RGB matrix as Media3 (see [untaggedMatrixOverride]).
     * Reads the decoder params, which carry only signalled tags, not mpv's own guesses.
     */
    private fun updateColorMatrixFilter() {
        val filter = untaggedMatrixFilter(
            decoderMatrix = mpv.getPropertyString("video-dec-params/colormatrix"),
            width = mpv.getPropertyInt("video-dec-params/w") ?: 0,
            height = mpv.getPropertyInt("video-dec-params/h") ?: 0,
        )
        setColorMatrixFilter(filter)
    }

    @Synchronized
    private fun setColorMatrixFilter(filter: String?) {
        if (filter == colorMatrixFilter) return
        if (colorMatrixFilter != null) {
            mpv.command(arrayOf("vf", "remove", "@$COLOR_MATRIX_FILTER_LABEL"))
        }
        if (filter != null) {
            mpv.command(arrayOf("vf", "add", filter))
        }
        colorMatrixFilter = filter
    }

    private fun applyUpscaleProperties() {
        if (gate.isReleased) return
        var config = buildMpvRenderConfig(currentProfile)
        val shaderPaths = if (config.userShaders.isNotEmpty()) {
            chainStore.resolve(config.userShaders, config.userShaderParams)
        } else {
            shaderStore.resolve(config.shaders)
        }
        if (shaderPaths == null) {
            // Shaders did not deploy — degrade to the properties-only path
            // so that Sharpen is not lost (Denoise degrades, per the contract).
            config = buildMpvRenderConfig(currentProfile, shadersAvailable = false)
        }
        mpv.setPropertyString("glsl-shaders", shaderPaths.orEmpty().joinToString(":"))
        config.properties.forEach { (name, value) ->
            mpv.setPropertyString(name, value)
        }
    }

    /** Runs off the main thread, so release() can happen between any two of these reads. */
    private fun buildStats(): DebugStats {
        if (gate.isReleased) return DebugStats(engine = ENGINE_NAME)
        val snapshot = state.value
        val profile = currentProfile
        val hwdec = gate.read { mpv.getPropertyString("hwdec-current") }
        return DebugStats(
            engine = ENGINE_NAME,
            videoCodec = gate.read { mpv.getPropertyString("video-codec") },
            videoDecoder = hwdec?.let { if (it == "no") "software" else it },
            sourceResolution = snapshot.takeIf { it.videoWidth > 0 }
                ?.let { "${it.videoWidth}x${it.videoHeight}" },
            outputResolution = gate.read { mpv.getPropertyString("android-surface-size") },
            videoFps = gate.read { mpv.getPropertyDouble("container-fps") }?.toFloat(),
            droppedFrames = gate.read { mpv.getPropertyInt("frame-drop-count") } ?: 0,
            // mpv counts what the filter chain actually outputs; Media3 derives
            // the same quantity from its rendered-buffer counter.
            renderFps = gate.read { mpv.getPropertyDouble("estimated-vf-fps") }?.toFloat()?.takeIf { it > 0f },
            bitrateKbps = gate.read { mpv.getPropertyInt("video-bitrate") }?.div(BITS_IN_KBIT),
            colorInfo = listOfNotNull(
                gate.read { mpv.getPropertyString("video-params/pixelformat") },
                gate.read { mpv.getPropertyString("video-params/colormatrix") },
            ).joinToString(" ").ifBlank { null },
            audioCodec = gate.read { mpv.getPropertyString("audio-codec") },
            audioChannels = gate.read { mpv.getPropertyInt("audio-params/channel-count") },
            audioSampleRateHz = gate.read { mpv.getPropertyInt("audio-params/samplerate") },
            upscaleProfile = profile.name,
            upscalePasses = profile.passes.map { it.describe() },
            extras = buildMap {
                gate.read { mpv.getPropertyString("current-vo") }?.let { put("vo", it) }
                gate.read { mpv.getPropertyString("mpv-version") }?.let { put("mpv", it) }
                // The actual user-shader chain as mpv sees it (short names).
                gate.read { mpv.getPropertyString("glsl-shaders") }?.takeIf { it.isNotBlank() }?.let { value ->
                    put("shaders", value.split(",", ":").joinToString(",") { it.substringAfterLast('/') })
                }
            },
        )
    }

    private fun Double.toMillis(): Long = (this * MS_IN_SECOND).toLong().coerceAtLeast(0)

    private fun isEmulator(): Boolean = android.os.Build.HARDWARE in setOf("goldfish", "ranchu", "cutf_cvm")

    private companion object {
        const val ENGINE_NAME = "libmpv"
        const val STATS_POLL_MS = 500L
        const val MS_IN_SECOND = 1000.0
        const val BITS_IN_KBIT = 1000
    }
}

class MpvEngineFactory(private val context: Context) : PlayerEngineFactory {
    override val type = EngineType.MPV
    override val features = emptySet<EngineFeature>()
    override fun create(): PlayerEngine = MpvPlayerEngine(context.applicationContext)
}

/** Coarse classification of libmpv's end-of-file error codes for the shared error screen. */
private fun mpvErrorKind(error: Int): PlaybackErrorKind = when (error) {
    MPVLib.MpvError.MPV_ERROR_UNKNOWN_FORMAT,
    MPVLib.MpvError.MPV_ERROR_UNSUPPORTED,
    MPVLib.MpvError.MPV_ERROR_NOTHING_TO_PLAY,
    MPVLib.MpvError.MPV_ERROR_VO_INIT_FAILED,
    MPVLib.MpvError.MPV_ERROR_AO_INIT_FAILED,
    -> PlaybackErrorKind.UNSUPPORTED
    MPVLib.MpvError.MPV_ERROR_LOADING_FAILED -> PlaybackErrorKind.SOURCE
    else -> PlaybackErrorKind.UNKNOWN
}

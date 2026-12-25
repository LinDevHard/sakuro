package com.rinwave.sakuro.core.player

import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.UpscaleProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * A single playback-engine abstraction (docs/architecture.md §4).
 * The UI works only with this interface and does not know the concrete engine.
 *
 * Every engine implements the abstract members. A member with an empty default names what
 * makes it optional: an [EngineFeature] the factory declares, or data in [PlayerState].
 */
interface PlayerEngine {

    val state: StateFlow<PlayerState>

    /** "Stats for nerds" — data for the debug overlay (docs/product/features.md §4). */
    val debugStats: Flow<DebugStats>

    fun load(media: MediaSource)

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    fun setSpeed(speed: Float)

    /** Mutes playback without changing the system media volume. */
    fun setMuted(muted: Boolean)

    /** Loads the current item again after an error and plays it from the same position where possible. */
    fun retry()

    /**
     * Publishes this engine as the app's media session (notification, lock screen, headset
     * buttons, background playback). Only the player screen calls it; benchmarks do not.
     * Part of [EngineFeature.BACKGROUND_PLAYBACK].
     */
    fun attachMediaSession() = Unit

    /**
     * The UI went to the background while playback continues: video decoding and effects
     * can stop, audio keeps going. False restores the picture.
     * Part of [EngineFeature.BACKGROUND_PLAYBACK].
     */
    fun setBackground(background: Boolean) = Unit

    /** Pins an adaptive-stream variant from [PlayerState.videoQualities]; null returns to automatic. */
    fun selectVideoQuality(qualityId: String?) = Unit

    /**
     * Previous/next video for the system media controls (notification, lock screen, headset
     * and car buttons). Null leaves that action out. Part of [EngineFeature.BACKGROUND_PLAYBACK].
     */
    fun setQueueNavigation(previous: (() -> Unit)?, next: (() -> Unit)?) = Unit

    /** Jumps to the live edge; only for engines that report [PlayerState.isLive]. */
    fun seekToLiveEdge() = Unit

    /**
     * The user is dragging the seek bar or swiping to seek. While on, [scrubTo] shows the frame
     * under the finger; engines without a fast-seek mode ignore both and seek on release.
     */
    fun setScrubbing(scrubbing: Boolean) = Unit

    /** A preview seek during scrubbing; the final position still goes through [seekTo]. */
    fun scrubTo(positionMs: Long) = Unit

    fun selectTrack(track: TrackSelection)

    fun addExternalSubtitle(subtitle: ExternalSubtitle) = addExternalSubtitles(listOf(subtitle))

    /** Adds several subtitle files at once and shows the first one. */
    fun addExternalSubtitles(subtitles: List<ExternalSubtitle>)

    /**
     * Shifts the sound against the picture: positive plays it later, negative earlier (for
     * headphones whose latency the system misreports). Applies while playing, without a seek.
     */
    fun setAudioDelay(delayMs: Int)

    /** Always applies the delay; the look needs [EngineFeature.SUBTITLE_STYLE]. */
    fun setSubtitlePreferences(preferences: SubtitlePreferences)

    /**
     * The single upscale application point: libmpv loads a `.glsl` chain,
     * Media3 builds a `GlEffect` list and calls `setVideoEffects()`.
     */
    fun applyUpscale(profile: UpscaleProfile)

    /**
     * Caps upscaling at the physical screen (see `DisplayUpscaleLimit`). Off by
     * default so benchmarks and reference captures stay unlimited; the player
     * turns it on from the user setting. Engines that already scale against
     * the real output (libmpv) may ignore it.
     */
    fun setUpscaleDisplayLimit(enabled: Boolean) = Unit

    /**
     * Before/after comparison: the part of the frame left of [split] (0..1 of the frame width)
     * shows the source without processing, the rest the processed frame; 0 turns it off and 1
     * shows the whole original. Applies live, without re-preparing, also while paused.
     * Needs [EngineFeature.UPSCALE_COMPARE].
     */
    fun setUpscaleCompare(split: Float) = Unit

    fun release()
}

// Display names for engines live in the UI layer (localized).

/**
 * Each engine module provides a factory for its engine;
 * the app modules (`androidApp`, `desktopApp`) register the target's available factories via DI.
 */
interface PlayerEngineFactory {
    val type: EngineType
    val features: Set<EngineFeature>
    fun create(): PlayerEngine
}

/** Registry of engines available on the current target/flavor. */
class EngineRegistry(factories: List<PlayerEngineFactory>) {

    init {
        require(factories.isNotEmpty()) { "At least one PlayerEngineFactory is required" }
    }

    private val byType = factories.associateBy { it.type }

    val available: List<EngineType> = factories.map { it.type }

    fun isAvailable(type: EngineType): Boolean = type in byType

    /** The selected type if available, otherwise the first available engine. */
    fun resolve(preferred: EngineType): EngineType = if (isAvailable(preferred)) preferred else available.first()

    /** What the engine that [create] returns for this type can do. */
    fun features(type: EngineType): Set<EngineFeature> = requireNotNull(byType[resolve(type)]).features

    fun create(type: EngineType): PlayerEngine = requireNotNull(byType[resolve(type)]).create()
}

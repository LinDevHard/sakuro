package com.rinwave.sakuro.core.settings

import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.FrameRateMatching
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * User settings: engine selection, upscale preset, debug overlay.
 * Storage — multiplatform-settings (SharedPreferences on Android, Preferences on JVM).
 */
class SakuroSettings(
    private val defaultEngine: EngineType,
    private val settings: Settings = Settings(),
) {

    val supportReminders = SupportReminders(settings)

    val engineType: StateFlow<EngineType>
        field = MutableStateFlow(
            settings.getStringOrNull(KEY_ENGINE)
                ?.let { stored -> EngineType.entries.firstOrNull { it.name == stored } }
                ?: defaultEngine,
        )

    val presetId: StateFlow<String>
        field = MutableStateFlow(settings.getString(KEY_PRESET, DEFAULT_PRESET_ID))

    /** The Auto preset may be offered: once, and only to someone who has never chosen a preset. */
    val mayOfferAutoPreset: StateFlow<Boolean>
        field = MutableStateFlow(
            settings.getStringOrNull(KEY_PRESET) == null && !settings.getBoolean(KEY_AUTO_PRESET_OFFERED, false),
        )

    val debugOverlay: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_DEBUG_OVERLAY, false))

    /**
     * Adaptive preset degradation (docs/architecture.md §5): thermals/drops/power-saving
     * simplify the applied chain. Turning it off pins the selected preset as-is —
     * needed for clean quality measurements (sakuro-bench).
     */
    val adaptiveEnabled: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_ADAPTIVE, true))

    /**
     * Cap upscaling at the physical screen resolution (DisplayUpscaleLimit).
     * Off = unlimited, as the preset asks — for comparisons and benchmarks.
     */
    val upscaleDisplayLimit: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_UPSCALE_DISPLAY_LIMIT, true))

    /**
     * Master switch for swipes/pinch in the player (docs/product/features.md §3.2);
     * taps and long-press always work.
     */
    val gesturesEnabled: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_GESTURES, true))

    /** Per-gesture switches, each honoured only while [gesturesEnabled] is on. */
    val gestureBrightness: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_GESTURE_BRIGHTNESS, true))

    val gestureVolume: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_GESTURE_VOLUME, true))

    val gestureSeek: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_GESTURE_SEEK, true))

    val gestureZoom: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_GESTURE_ZOOM, true))

    /**
     * Swipe down in the middle third of the player enters PiP (docs/product/features.md §3).
     * With it off the middle third belongs to brightness/volume again.
     */
    val gesturePip: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_GESTURE_PIP, true))

    /** Double tap on the left/right third seeks by [seekStepSec]; off — those taps do nothing special. */
    val doubleTapSeek: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_DOUBLE_TAP_SEEK, true))

    /** Double tap in the middle toggles play/pause. */
    val doubleTapPlayPause: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_DOUBLE_TAP_PLAY_PAUSE, true))

    /** Seek step of the double tap and the ±seek buttons, one of [SEEK_STEPS_SEC]. */
    val seekStepSec: StateFlow<Int>
        field = MutableStateFlow(
            settings.getInt(KEY_SEEK_STEP_SEC, SEEK_STEP_DEFAULT_SEC).takeIf { it in SEEK_STEPS_SEC }
                ?: SEEK_STEP_DEFAULT_SEC,
        )

    /** Holding the finger on the video speeds playback up to [longPressSpeed]. */
    val longPressSpeedUp: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_LONG_PRESS_SPEED_UP, true))

    /** Playback speed while the finger is held, one of [LONG_PRESS_SPEEDS]. */
    val longPressSpeed: StateFlow<Float>
        field = MutableStateFlow(
            settings.getFloat(KEY_LONG_PRESS_SPEED, LONG_PRESS_SPEED_DEFAULT).takeIf { it in LONG_PRESS_SPEEDS }
                ?: LONG_PRESS_SPEED_DEFAULT,
        )

    val sceneAccent: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_SCENE_ACCENT, false))

    /** Vibration on player gestures and controls (docs/product/features.md §3). */
    val playerHaptics: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_PLAYER_HAPTICS, true))

    /** Swipe sensitivity multiplier (docs/product/features.md §3.2), [SENSITIVITY_MIN]..[SENSITIVITY_MAX]. */
    val gestureSensitivity: StateFlow<Float>
        field = MutableStateFlow(
            settings.getFloat(KEY_GESTURE_SENSITIVITY, SENSITIVITY_DEFAULT)
                .coerceIn(SENSITIVITY_MIN, SENSITIVITY_MAX),
        )

    val subtitlePreferences: StateFlow<SubtitlePreferences>
        field = MutableStateFlow(
            SubtitlePreferences(
                fontSizeSp = settings.getFloat("subtitle_font_size", 20f),
                backgroundEnabled = settings.getBoolean("subtitle_background", true),
                bottomPaddingFraction = settings.getFloat("subtitle_bottom_padding", 0.08f),
                delayMs = settings.getLong("subtitle_delay_ms", 0L),
                preferredLanguage = settings.getString("subtitle_language", ""),
            ).normalized(),
        )

    fun setSubtitlePreferences(value: SubtitlePreferences) {
        val normalized = value.normalized()
        settings.putFloat("subtitle_font_size", normalized.fontSizeSp)
        settings.putBoolean("subtitle_background", normalized.backgroundEnabled)
        settings.putFloat("subtitle_bottom_padding", normalized.bottomPaddingFraction)
        settings.putLong("subtitle_delay_ms", normalized.delayMs)
        settings.putString("subtitle_language", normalized.preferredLanguage)
        subtitlePreferences.value = normalized
    }

    fun setEngineType(type: EngineType) {
        settings.putString(KEY_ENGINE, type.name)
        engineType.value = type
    }

    fun setPresetId(id: String) {
        settings.putString(KEY_PRESET, id)
        presetId.value = id
        mayOfferAutoPreset.value = false
    }

    fun markAutoPresetOffered() {
        settings.putBoolean(KEY_AUTO_PRESET_OFFERED, true)
        mayOfferAutoPreset.value = false
    }

    fun setDebugOverlay(enabled: Boolean) {
        settings.putBoolean(KEY_DEBUG_OVERLAY, enabled)
        debugOverlay.value = enabled
    }

    fun setAdaptiveEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_ADAPTIVE, enabled)
        adaptiveEnabled.value = enabled
    }

    /** Keep playing (audio) with a media notification when the app leaves the screen. */
    val backgroundPlayback: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_BACKGROUND_PLAYBACK, true))

    fun setBackgroundPlayback(enabled: Boolean) {
        settings.putBoolean(KEY_BACKGROUND_PLAYBACK, enabled)
        backgroundPlayback.value = enabled
    }

    /** Disk cache for network streams in MiB; 0 turns caching off. */
    val streamCacheLimitMb: StateFlow<Int>
        field = MutableStateFlow(
            settings.getInt(KEY_STREAM_CACHE_MB, DEFAULT_STREAM_CACHE_MB).coerceIn(0, MAX_STREAM_CACHE_MB),
        )

    fun setStreamCacheLimitMb(value: Int) {
        val clamped = value.coerceIn(0, MAX_STREAM_CACHE_MB)
        settings.putInt(KEY_STREAM_CACHE_MB, clamped)
        streamCacheLimitMb.value = clamped
    }

    /**
     * Audio offset against the picture: positive plays the sound later, negative earlier
     * (Bluetooth headphones that lag behind the video). A device property, so it is global.
     */
    val audioDelayMs: StateFlow<Int>
        field = MutableStateFlow(
            settings.getInt(KEY_AUDIO_DELAY_MS, 0).coerceIn(-MAX_AUDIO_DELAY_MS, MAX_AUDIO_DELAY_MS),
        )

    fun setAudioDelayMs(value: Int) {
        val clamped = value.coerceIn(-MAX_AUDIO_DELAY_MS, MAX_AUDIO_DELAY_MS)
        settings.putInt(KEY_AUDIO_DELAY_MS, clamped)
        audioDelayMs.value = clamped
    }

    /**
     * Experimental: FFmpeg decodes audio before the platform decoders (Media3 engine), which also
     * turns off passthrough. Off, it only covers formats the device lacks. Applies to the next video.
     */
    val preferSoftwareAudio: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_PREFER_SOFTWARE_AUDIO, false))

    fun setPreferSoftwareAudio(enabled: Boolean) {
        settings.putBoolean(KEY_PREFER_SOFTWARE_AUDIO, enabled)
        preferSoftwareAudio.value = enabled
    }

    /** Full ASS/SSA rendering with libass (Media3 engine); applies to the next video. */
    val assRenderer: StateFlow<Boolean>
        field = MutableStateFlow(settings.getBoolean(KEY_ASS_RENDERER, true))

    fun setAssRenderer(enabled: Boolean) {
        settings.putBoolean(KEY_ASS_RENDERER, enabled)
        assRenderer.value = enabled
    }

    /** Display refresh rate follows the video frame rate; seamless-only by default. */
    val frameRateMatching: StateFlow<FrameRateMatching>
        field = MutableStateFlow(
            settings.getStringOrNull(KEY_FRAME_RATE_MATCHING)
                ?.let { stored -> FrameRateMatching.entries.firstOrNull { it.name == stored } }
                ?: FrameRateMatching.SEAMLESS,
        )

    fun setFrameRateMatching(value: FrameRateMatching) {
        settings.putString(KEY_FRAME_RATE_MATCHING, value.name)
        frameRateMatching.value = value
    }

    fun setUpscaleDisplayLimit(enabled: Boolean) {
        settings.putBoolean(KEY_UPSCALE_DISPLAY_LIMIT, enabled)
        upscaleDisplayLimit.value = enabled
    }

    fun setGesturesEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_GESTURES, enabled)
        gesturesEnabled.value = enabled
    }

    fun setGestureBrightness(enabled: Boolean) {
        settings.putBoolean(KEY_GESTURE_BRIGHTNESS, enabled)
        gestureBrightness.value = enabled
    }

    fun setGestureVolume(enabled: Boolean) {
        settings.putBoolean(KEY_GESTURE_VOLUME, enabled)
        gestureVolume.value = enabled
    }

    fun setGestureSeek(enabled: Boolean) {
        settings.putBoolean(KEY_GESTURE_SEEK, enabled)
        gestureSeek.value = enabled
    }

    fun setGestureZoom(enabled: Boolean) {
        settings.putBoolean(KEY_GESTURE_ZOOM, enabled)
        gestureZoom.value = enabled
    }

    fun setGesturePip(enabled: Boolean) {
        settings.putBoolean(KEY_GESTURE_PIP, enabled)
        gesturePip.value = enabled
    }

    fun setDoubleTapSeek(enabled: Boolean) {
        settings.putBoolean(KEY_DOUBLE_TAP_SEEK, enabled)
        doubleTapSeek.value = enabled
    }

    fun setDoubleTapPlayPause(enabled: Boolean) {
        settings.putBoolean(KEY_DOUBLE_TAP_PLAY_PAUSE, enabled)
        doubleTapPlayPause.value = enabled
    }

    fun setSeekStepSec(value: Int) {
        if (value !in SEEK_STEPS_SEC) return
        settings.putInt(KEY_SEEK_STEP_SEC, value)
        seekStepSec.value = value
    }

    fun setLongPressSpeedUp(enabled: Boolean) {
        settings.putBoolean(KEY_LONG_PRESS_SPEED_UP, enabled)
        longPressSpeedUp.value = enabled
    }

    fun setLongPressSpeed(value: Float) {
        if (value !in LONG_PRESS_SPEEDS) return
        settings.putFloat(KEY_LONG_PRESS_SPEED, value)
        longPressSpeed.value = value
    }

    fun setSceneAccent(enabled: Boolean) {
        settings.putBoolean(KEY_SCENE_ACCENT, enabled)
        sceneAccent.value = enabled
    }

    fun setPlayerHaptics(enabled: Boolean) {
        settings.putBoolean(KEY_PLAYER_HAPTICS, enabled)
        playerHaptics.value = enabled
    }

    fun setGestureSensitivity(value: Float) {
        val clamped = value.coerceIn(SENSITIVITY_MIN, SENSITIVITY_MAX)
        settings.putFloat(KEY_GESTURE_SENSITIVITY, clamped)
        gestureSensitivity.value = clamped
    }

    companion object {
        const val SENSITIVITY_MIN = 0.5f
        const val SENSITIVITY_MAX = 2f
        const val SENSITIVITY_DEFAULT = 1f

        val SEEK_STEPS_SEC = listOf(5, 10, 15, 30)
        const val SEEK_STEP_DEFAULT_SEC = 10
        val LONG_PRESS_SPEEDS = listOf(1.5f, 2f, 3f)
        const val LONG_PRESS_SPEED_DEFAULT = 2f

        private const val KEY_ENGINE = "engine_type"
        private const val KEY_PRESET = "upscale_preset_id"
        private const val KEY_AUTO_PRESET_OFFERED = "auto_preset_offered"
        private const val KEY_DEBUG_OVERLAY = "debug_overlay"
        private const val KEY_ADAPTIVE = "adaptive_enabled"
        private const val KEY_UPSCALE_DISPLAY_LIMIT = "upscale_display_limit"
        private const val KEY_GESTURES = "player_gestures"
        private const val KEY_GESTURE_BRIGHTNESS = "player_gesture_brightness"
        private const val KEY_GESTURE_VOLUME = "player_gesture_volume"
        private const val KEY_GESTURE_SEEK = "player_gesture_seek"
        private const val KEY_GESTURE_ZOOM = "player_gesture_zoom"
        private const val KEY_GESTURE_PIP = "player_gesture_pip"
        private const val KEY_DOUBLE_TAP_SEEK = "player_double_tap_seek"
        private const val KEY_DOUBLE_TAP_PLAY_PAUSE = "player_double_tap_play_pause"
        private const val KEY_SEEK_STEP_SEC = "player_seek_step_sec"
        private const val KEY_LONG_PRESS_SPEED_UP = "player_long_press_speed_up"
        private const val KEY_LONG_PRESS_SPEED = "player_long_press_speed"
        private const val KEY_SCENE_ACCENT = "scene_accent"
        private const val KEY_PLAYER_HAPTICS = "player_haptics"
        private const val KEY_GESTURE_SENSITIVITY = "player_gesture_sensitivity"
        private const val KEY_ASS_RENDERER = "subtitles_ass_renderer"
        private const val KEY_PREFER_SOFTWARE_AUDIO = "player_prefer_software_audio"
        private const val KEY_AUDIO_DELAY_MS = "player_audio_delay_ms"
        private const val KEY_FRAME_RATE_MATCHING = "player_frame_rate_matching"
        private const val KEY_BACKGROUND_PLAYBACK = "player_background_playback"
        private const val KEY_STREAM_CACHE_MB = "stream_cache_limit_mb"
        private const val DEFAULT_STREAM_CACHE_MB = 1024
        private const val MAX_STREAM_CACHE_MB = 16 * 1024
        private const val DEFAULT_PRESET_ID = "off"

        /** ±2 s covers Bluetooth (100–500 ms) and badly muxed files; beyond that the file is broken. */
        const val MAX_AUDIO_DELAY_MS = 2_000
        const val AUDIO_DELAY_STEP_MS = 50
    }
}

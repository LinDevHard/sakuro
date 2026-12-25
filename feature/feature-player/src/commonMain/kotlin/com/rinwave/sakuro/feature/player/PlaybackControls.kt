package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SkipSegments
import com.rinwave.sakuro.core.settings.SakuroSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Transport: what plays now, play and pause, seeking, speed, stream quality. */
internal class PlaybackControls(
    private val engine: PlayerEngine,
    private val settings: SakuroSettings,
) {
    val state: StateFlow<PlayerState> = engine.state
    val debugStats: Flow<DebugStats> = engine.debugStats

    /** Playing faster while the finger is held. */
    val speedBoost: StateFlow<Boolean>
        field = MutableStateFlow(false)
    private var speedBeforeBoost = 1f

    fun play() = engine.play()

    fun pause() = engine.pause()

    /** Returns whether the video plays now. */
    fun togglePlay(): Boolean {
        val play = !state.value.isPlaying
        if (play) engine.play() else engine.pause()
        return play
    }

    fun seekTo(positionMs: Long) = engine.seekTo(positionMs)

    /** False when there is nowhere to go. */
    fun seekBySeconds(seconds: Int): Boolean {
        val playback = state.value
        val target = playback.relativeSeekTarget(seconds) ?: return false
        if (target == playback.positionMs) return false
        engine.seekTo(target)
        return true
    }

    /** "+85 s" for files without chapters: the usual length of an anime opening. */
    fun skipOpeningLength() {
        val playback = state.value
        engine.seekTo((playback.positionMs + SkipSegments.OPENING_JUMP_MS).coerceAtMost(playback.durationMs))
    }

    fun seekToLiveEdge() = engine.seekToLiveEdge()

    /** While a finger moves over the timeline, [scrubTo] previews; [seekTo] sets the final position. */
    fun setScrubbing(scrubbing: Boolean) = engine.setScrubbing(scrubbing)

    fun scrubTo(positionMs: Long) = engine.scrubTo(positionMs)

    fun setSpeed(speed: Float) = engine.setSpeed(speed)

    fun startSpeedBoost() {
        if (!speedBoost.value) speedBeforeBoost = state.value.speed
        speedBoost.value = true
        engine.setSpeed(settings.longPressSpeed.value)
    }

    fun stopSpeedBoost() {
        if (!speedBoost.value) return
        speedBoost.value = false
        engine.setSpeed(speedBeforeBoost)
    }

    fun selectVideoQuality(qualityId: String?) = engine.selectVideoQuality(qualityId)
}

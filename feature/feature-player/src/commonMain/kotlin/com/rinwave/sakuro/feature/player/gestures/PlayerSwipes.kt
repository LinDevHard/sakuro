package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.IntSize
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.feature.player.PlaybackControls
import com.rinwave.sakuro.feature.player.PlayerScreenState
import com.rinwave.sakuro.feature.player.PlayerSystemControls
import com.rinwave.sakuro.feature.player.hud.LevelControl
import com.rinwave.sakuro.feature.player.hud.PlayerHud

/** Swipes and pinches: seek, brightness and volume, zoom, and a swipe down into PiP. */
@Suppress("LongParameterList")
internal class PlayerSwipes(
    private val ui: PlayerScreenState,
    private val playback: PlaybackControls,
    private val zoom: ZoomController,
    private val systemControls: PlayerSystemControls,
    private val haptics: HapticFeedback,
    private val sensitivity: () -> Float,
    private val size: () -> IntSize,
    private val enterPip: (() -> Unit)?,
) : PlayerGestureCallbacks {
    private var seekSession: SeekSwipeSession? = null
    private var seekStartMs = 0L
    private var seekTargetMs = 0L
    private var levelSession: LevelSwipeSession? = null
    private var levelControl = LevelControl.BRIGHTNESS
    private var pipSession: PipSwipeSession? = null
    private var pipArmed = false

    // Haptic ticks when a swipe hits a bound or arms PiP (docs/product/features.md §3).
    private var seekEdge = EdgeLatch()
    private var levelEdge = EdgeLatch()
    private var pipEdge = EdgeLatch()

    override fun onSeekStart() {
        ui.onGestureStart()
        val current = playback.state.value
        seekStartMs = current.positionMs
        seekTargetMs = current.positionMs
        seekSession = SeekSwipeSession(
            startPositionMs = current.positionMs,
            durationMs = current.durationMs,
            widthPx = size().width.toFloat(),
            sensitivity = sensitivity(),
        )
        seekEdge = EdgeLatch(current.isAtSeekBound(current.positionMs))
        playback.setScrubbing(true)
    }

    override fun onSeekDrag(totalDxPx: Float) {
        val session = seekSession ?: return
        seekTargetMs = session.positionFor(totalDxPx)
        val current = playback.state.value
        if (seekEdge.update(current.isAtSeekBound(seekTargetMs))) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        ui.gestureHud = PlayerHud.Seek(seekTargetMs, seekTargetMs - seekStartMs)
        playback.scrubTo(seekTargetMs)
    }

    override fun onSeekEnd() {
        if (seekSession != null) playback.seekTo(seekTargetMs)
        playback.setScrubbing(false)
        seekSession = null
        ui.onGestureEnd()
    }

    override fun onLevelStart(leftSide: Boolean) {
        ui.onGestureStart()
        levelControl = if (leftSide) LevelControl.BRIGHTNESS else LevelControl.VOLUME
        val start = when (levelControl) {
            LevelControl.BRIGHTNESS -> systemControls.brightness
            LevelControl.VOLUME -> systemControls.volume
        }
        levelSession = LevelSwipeSession(start, size().height.toFloat(), sensitivity())
        levelEdge = EdgeLatch(start.isLevelBound())
    }

    override fun onLevelDrag(totalDyPx: Float) {
        val session = levelSession ?: return
        val level = session.levelFor(totalDyPx)
        if (levelEdge.update(level.isLevelBound())) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        when (levelControl) {
            LevelControl.BRIGHTNESS -> systemControls.setBrightness(level)
            LevelControl.VOLUME -> systemControls.setVolume(level)
        }
        ui.gestureHud = PlayerHud.Level(levelControl, level)
    }

    override fun onLevelEnd() {
        levelSession = null
        ui.onGestureEnd()
    }

    override fun onPinch(focus: Offset, pan: Offset, factor: Float, timeMs: Long) {
        // A readout lingering from the previous swipe must not cover the zoom.
        ui.gestureHud = null
        val video = playback.state.value
        val frame = IntSize(video.videoWidth, video.videoHeight)
        if (zoom.drag(size(), frame, focus, pan, factor, timeMs)) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    override fun onPinchEnd(timeMs: Long) {
        val video = playback.state.value
        val frame = IntSize(video.videoWidth, video.videoHeight)
        if (zoom.release(size(), frame, timeMs)) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    override fun onPipStart() {
        ui.onGestureStart()
        pipSession = PipSwipeSession(size().height.toFloat(), sensitivity())
        pipArmed = false
        pipEdge = EdgeLatch()
        ui.gestureHud = PlayerHud.Pip(armed = false)
    }

    override fun onPipDrag(totalDyPx: Float) {
        val session = pipSession ?: return
        pipArmed = session.isArmed(totalDyPx)
        if (pipEdge.update(pipArmed)) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        ui.gestureHud = PlayerHud.Pip(pipArmed)
    }

    override fun onPipEnd() {
        val enter = pipArmed && pipSession != null
        pipSession = null
        pipArmed = false
        ui.onPipGestureEnd()
        if (enter) {
            ui.controlsVisible = false
            enterPip?.invoke()
        }
    }
}

/** A seek target at the very start or end of the media (a haptic tick while scrubbing). */
private fun PlayerState.isAtSeekBound(targetMs: Long): Boolean =
    targetMs <= 0L || (durationMs > 0L && targetMs >= durationMs)

/** Brightness/volume at 0 % or 100 %. */
private fun Float.isLevelBound(): Boolean = this <= 0f || this >= 1f

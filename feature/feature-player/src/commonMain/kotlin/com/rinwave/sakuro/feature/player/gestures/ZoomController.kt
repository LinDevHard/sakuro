package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Direct updates while touching the frame, one interruptible spring after release. */
internal class ZoomController(private val scope: CoroutineScope) {
    var value by mutableStateOf(VideoZoom())
        private set
    var visible by mutableStateOf(false)
        private set
    var fill by mutableStateOf(1f)
        private set
    private var motion: Job? = null
    private var focus = Offset.Zero
    private var displacement = Offset.Zero
    private val tracker = VelocityTracker()
    private var pinch: PinchScale? = null
    private var anchor: Float? = null

    fun clear() {
        motion?.cancel()
        value = VideoZoom()
        visible = false
        clearTracking()
    }

    private fun clearTracking() {
        tracker.resetTracking()
        displacement = Offset.Zero
        pinch = null
        anchor = null
    }

    /** Returns true once when entering a snap zone. Track pan independently of pinch scale. */
    @Suppress("LongParameterList") // Geometry and timestamped pointer deltas.
    fun drag(viewport: IntSize, video: IntSize, center: Offset, pan: Offset, factor: Float, timeMs: Long): Boolean {
        motion?.cancel()
        motion = null
        visible = true
        fill = fillScale(viewport, video)
        focus = center + pan
        displacement += pan
        tracker.addPosition(timeMs, displacement)
        val previous = value.scale
        val session = pinch ?: PinchScale(previous, fill).also { pinch = it }
        val requested = session.update(factor)
        value = value.transform(viewport, video, center, pan, requested, elastic = true)
        val zone = when {
            requested <= 1f -> 1f
            requested == fill -> fill
            requested >= MAX_ZOOM -> MAX_ZOOM
            else -> null
        }
        val tick = zone != null && zone != anchor && previous != zone && previous != value.scale
        anchor = zone
        return tick
    }

    fun release(viewport: IntSize, video: IntSize, timeMs: Long): Boolean {
        tracker.addPosition(timeMs, displacement)
        val velocity = tracker.calculateVelocity()
        val cap = minOf(viewport.width, viewport.height) * 0.35f
        val travel = Offset(velocity.x, velocity.y) * 0.12f
        val pan = travel * (cap / travel.getDistance().coerceAtLeast(1f)).coerceAtMost(1f)
        val scale = pinch?.release(value.scale) ?: value.scale
        val bounded = value.transform(viewport, video, focus, pan, scale)
        val tick = scale == fill && anchor != fill && value.scale != fill
        settle(bounded)
        return tick
    }

    fun setScale(scale: Float) = settle(VideoZoom(scale.coerceIn(1f, MAX_ZOOM)))

    fun reset() = settle(VideoZoom())

    private fun settle(target: VideoZoom) {
        motion?.cancel()
        clearTracking()
        visible = true
        val start = value
        motion = scope.launch {
            if (start != target) {
                animate(0f, 1f, animationSpec = spring(dampingRatio = 1f, stiffness = 360f)) { t, _ ->
                    value = VideoZoom(
                        start.scale + (target.scale - start.scale) * t,
                        start.offset + (target.offset - start.offset) * t,
                    )
                }
                value = target
            }
            delay(550)
            visible = false
        }
    }
}

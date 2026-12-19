package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.rinwave.sakuro.core.model.ScaleMode
import com.rinwave.sakuro.feature.player.controls.displayedFrameRect

internal const val MAX_ZOOM = 4f

internal data class VideoZoom(val scale: Float = 1f, val offset: Offset = Offset.Zero) {
    @Suppress("LongParameterList") // Geometry and per-event deltas.
    fun transform(
        viewport: IntSize,
        video: IntSize,
        focus: Offset,
        pan: Offset,
        factor: Float,
        elastic: Boolean = false,
    ): VideoZoom {
        if (!focus.x.isFinite() || !focus.y.isFinite() || !factor.isFinite()) return this
        val requested = scale * factor
        val next = if (elastic) {
            resisted(requested, 1f, MAX_ZOOM, 0.07f)
        } else {
            requested.coerceIn(1f, MAX_ZOOM)
        }
        if (next == 1f) return VideoZoom()
        val width = viewport.width.toFloat()
        val height = viewport.height.toFloat()
        val frame = displayedFrameRect(width, height, video.width, video.height, ScaleMode.FIT, next)
        // Keep the same video point under the moving centroid until a frame edge is reached.
        val anchor = focus - Offset(width / 2f, height / 2f)
        val moved = anchor + (offset - anchor) * (next / scale) + pan
        val limitX = (-frame.left).coerceAtLeast(0f)
        val limitY = (-frame.top).coerceAtLeast(0f)
        val stretch = if (elastic) minOf(width, height) * 0.035f else 0f
        val x = resisted(moved.x, -limitX, limitX, stretch)
        val y = resisted(moved.y, -limitY, limitY, stretch)
        return VideoZoom(next, Offset(x, y))
    }
}

// A bounded rubber band outside the frame. A zero allowance is a hard stop.
private fun resisted(value: Float, low: Float, high: Float, allowance: Float): Float {
    val bound = value.coerceIn(low, high)
    val delta = value - bound
    if (allowance == 0f || delta == 0f) return bound
    return bound + delta * allowance / (allowance + kotlin.math.abs(delta))
}

internal fun fillScale(viewport: IntSize, video: IntSize): Float {
    if (minOf(viewport.width, viewport.height, video.width, video.height) <= 0) return 1f
    val ratio = video.width.toFloat() / video.height * viewport.height / viewport.width
    return maxOf(ratio, 1f / ratio)
}

internal fun snapScale(scale: Float, fill: Float): Float = when {
    fill in 1.01f..MAX_ZOOM && kotlin.math.abs(scale - fill) < minOf(0.04f * fill, kotlin.math.abs(scale - 1f)) -> fill
    scale <= 1.05f -> 1f
    else -> scale.coerceAtMost(MAX_ZOOM)
}

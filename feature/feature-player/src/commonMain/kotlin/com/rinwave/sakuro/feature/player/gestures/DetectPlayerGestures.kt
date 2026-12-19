package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs

/** Player gesture callbacks; sessions ([SeekSwipeSession] etc.) are created by the caller in on*Start. */
internal interface PlayerGestureCallbacks {

    fun onSeekStart()

    fun onSeekDrag(totalDxPx: Float)

    fun onSeekEnd()

    /**
     * @param leftSide the gesture started in the left half of the screen (brightness),
     * otherwise the right (volume).
     */
    fun onLevelStart(leftSide: Boolean)

    fun onLevelDrag(totalDyPx: Float)

    fun onLevelEnd()

    fun onPinch(focus: Offset, pan: Offset, factor: Float, timeMs: Long)

    fun onPinchEnd(timeMs: Long)

    fun onPipStart()

    /** @param totalDyPx downward displacement since the gesture start (positive = down). */
    fun onPipDrag(totalDyPx: Float)

    fun onPipEnd()
}

internal enum class GestureKind { SEEK, LEVEL, PINCH, PIP }

/**
 * Which player gestures are active. A disabled gesture is never classified, so its
 * events stay unconsumed and pass through instead of being silently swallowed.
 * Brightness and volume are the two sides of a vertical swipe (left / right).
 */
internal data class PlayerGestureConfig(
    val seek: Boolean = true,
    val brightness: Boolean = true,
    val volume: Boolean = true,
    val zoom: Boolean = true,
    val pip: Boolean = false,
)

/**
 * Classifies a gesture once it leaves the touch slop; null — not decided yet, or the
 * matching gesture is off. A downward swipe that starts in the middle third goes to PiP
 * when [PlayerGestureConfig.pip] is on; an upward one there still drives brightness/volume
 * by the half it started in, as do all vertical swipes when PiP is off.
 */
@Suppress("ReturnCount")
internal fun classifyGesture(
    config: PlayerGestureConfig,
    pointerCount: Int,
    /** Where the finger went down, as a fraction of the width (0 = left edge). */
    downXFraction: Float,
    totalPan: Offset,
    slop: Float,
): GestureKind? {
    if (pointerCount > 1) return GestureKind.PINCH.takeIf { config.zoom }
    val dx = abs(totalPan.x)
    val dy = abs(totalPan.y)
    if (dx > slop && dx > dy) return GestureKind.SEEK.takeIf { config.seek }
    if (dy > slop && dy > dx) {
        val middle = downXFraction >= 1f / 3f && downXFraction <= 2f / 3f
        if (config.pip && middle && totalPan.y > 0f) return GestureKind.PIP
        val leftSide = downXFraction < 1f / 2f
        return GestureKind.LEVEL.takeIf { if (leftSide) config.brightness else config.volume }
    }
    return null
}

/**
 * Player swipes and pinch (docs/product/features.md §3) on top of detectTapGestures:
 * below the touchSlop threshold events are not consumed (taps and long-press live
 * in a sibling pointerInput); above it they are consumed and the tap detector is cancelled.
 * If events are already consumed (long-press speed-up), the gesture does not start.
 */
@Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements") // the gesture state machine —
// a single pass over awaitEachGesture; splitting it would break the shared state (kind/totalPan/cancelled)
internal suspend fun PointerInputScope.detectPlayerGestures(
    config: PlayerGestureConfig = PlayerGestureConfig(),
    callbacks: PlayerGestureCallbacks,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var kind: GestureKind? = null
        var totalPan = Offset.Zero
        var cancelled = false
        var timeMs: Long

        while (true) {
            val event = awaitPointerEvent()
            timeMs = event.changes.first().uptimeMillis
            val anyPressed = event.changes.any { it.pressed }
            if (kind == null && event.changes.any { it.isConsumed }) cancelled = true
            if (cancelled) {
                if (!anyPressed) break else continue
            }
            if (!anyPressed) break

            totalPan += event.calculatePan()

            if (kind == null) {
                kind = classifyGesture(
                    config = config,
                    pointerCount = event.changes.count { it.pressed },
                    downXFraction = down.position.x / size.width,
                    totalPan = totalPan,
                    slop = viewConfiguration.touchSlop,
                )
                when (kind) {
                    GestureKind.SEEK -> callbacks.onSeekStart()
                    GestureKind.LEVEL -> callbacks.onLevelStart(down.position.x < size.width / 2f)
                    GestureKind.PIP -> callbacks.onPipStart()
                    else -> Unit
                }
            }

            if (kind != null) {
                event.changes.forEach { if (it.positionChanged()) it.consume() }
                when (kind) {
                    GestureKind.SEEK -> callbacks.onSeekDrag(totalPan.x)
                    GestureKind.LEVEL -> callbacks.onLevelDrag(totalPan.y)
                    GestureKind.PINCH -> callbacks.onPinch(
                        event.calculateCentroid(useCurrent = false),
                        event.calculatePan(),
                        event.calculateZoom(),
                        timeMs,
                    )
                    GestureKind.PIP -> callbacks.onPipDrag(totalPan.y)
                }
            }
        }

        when (kind) {
            GestureKind.SEEK -> callbacks.onSeekEnd()
            GestureKind.LEVEL -> callbacks.onLevelEnd()
            GestureKind.PINCH -> callbacks.onPinchEnd(timeMs)
            GestureKind.PIP -> callbacks.onPipEnd()
            null -> Unit
        }
    }
}

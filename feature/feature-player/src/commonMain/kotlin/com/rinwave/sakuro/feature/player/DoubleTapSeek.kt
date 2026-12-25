package com.rinwave.sakuro.feature.player

import androidx.compose.ui.input.key.key
import com.rinwave.sakuro.core.player.PlayerState
import kotlin.math.abs

internal const val DOUBLE_TAP_LINGER_MS = 800L

/** Accumulated double-tap seek indicator, +/-N seconds per side. */
internal data class DoubleTapSeek(
    val forward: Boolean,
    val totalMs: Long,
    val targetMs: Long,
    val key: Int,
    val verticalFraction: Float,
)

internal fun PlayerState.seekStep(previous: DoubleTapSeek?, seconds: Int, verticalFraction: Float): DoubleTapSeek? {
    // The engine may still report the pre-seek position when the next double tap arrives.
    val forward = seconds > 0
    val start = previous?.targetMs ?: positionMs
    val target = copy(positionMs = start).relativeSeekTarget(seconds) ?: return null
    if (target == start) return null
    val carried = previous?.takeIf { it.forward == forward }?.totalMs ?: 0L
    return DoubleTapSeek(
        forward = forward,
        totalMs = carried + abs(target - start),
        targetMs = target,
        key = (previous?.key ?: 0) + 1,
        verticalFraction = verticalFraction,
    )
}

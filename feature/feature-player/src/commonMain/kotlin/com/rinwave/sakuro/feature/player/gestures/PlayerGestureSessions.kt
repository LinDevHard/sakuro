package com.rinwave.sakuro.feature.player.gestures

/**
 * Pure math for player gestures (docs/product/features.md §3): a session lives from the start
 * to the end of one gesture and turns the finger's total displacement into a value.
 * No Compose dependencies — the logic is covered by unit tests on desktop.
 */

/**
 * Horizontal swipe — seek: a full-width swipe corresponds to
 * ±[fullWidthSeekMs] × [sensitivity] from the position at the gesture start.
 */
internal class SeekSwipeSession(
    private val startPositionMs: Long,
    private val durationMs: Long,
    private val widthPx: Float,
    private val sensitivity: Float = 1f,
    private val fullWidthSeekMs: Long = FULL_WIDTH_SEEK_MS,
) {
    fun positionFor(totalDxPx: Float): Long {
        val delta = (totalDxPx / widthPx * fullWidthSeekMs * sensitivity).toLong()
        val upperBound = if (durationMs > 0) durationMs else Long.MAX_VALUE
        return (startPositionMs + delta).coerceIn(0L, upperBound)
    }

    companion object {
        const val FULL_WIDTH_SEEK_MS = 90_000L
    }
}

/**
 * Vertical swipe — brightness/volume: a full-height swipe covers
 * the range 0..1 × [sensitivity]; moving up increases the value.
 */
internal class LevelSwipeSession(
    private val startLevel: Float,
    private val heightPx: Float,
    private val sensitivity: Float = 1f,
) {
    fun levelFor(totalDyPx: Float): Float =
        (startLevel - totalDyPx / heightPx * sensitivity).coerceIn(0f, 1f)
}

/**
 * Swipe down — PiP: the swipe arms once it covers [ARM_FRACTION] / [sensitivity] of the
 * height; releasing while armed enters PiP, dragging back up disarms it.
 */
internal class PipSwipeSession(
    private val heightPx: Float,
    private val sensitivity: Float = 1f,
) {
    fun isArmed(totalDyPx: Float): Boolean = totalDyPx >= heightPx * ARM_FRACTION / sensitivity

    companion object {
        const val ARM_FRACTION = 0.2f
    }
}

/**
 * Fires once each time a condition becomes true (a level hitting 0/100 %, a seek hitting
 * the start/end, a PiP swipe arming) so haptics mark the moment instead of buzzing on
 * every drag event. Starts from [initial], so a gesture that begins at a bound stays quiet.
 */
internal class EdgeLatch(initial: Boolean = false) {
    private var active = initial

    /** @return true on a false → true transition. */
    fun update(now: Boolean): Boolean {
        val rising = now && !active
        active = now
        return rising
    }
}

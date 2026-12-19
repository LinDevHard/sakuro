package com.rinwave.sakuro.feature.player.gestures

// A short pinch traverses fit to fill regardless of the aspect ratio. The flat
// interval absorbs another 25% of finger travel before free zoom takes over.
private const val FILL_START = 1.2f
private const val FREE_START = 1.5f
private const val MIN_FILL = 1.01f

internal class PinchScale(private val start: Float, private val fill: Float) {
    private val staged = fill in MIN_FILL..MAX_ZOOM
    private var travel = 1f
    private val origin = when {
        !staged || start == fill -> 1f
        start > fill -> FREE_START * (start / fill)
        start <= 1f -> start
        else -> interruptedPosition()
    }

    // Invert smoothstep once if a new pinch interrupts the spring between fit and fill.
    private fun interruptedPosition(): Float {
        val fraction = (start - 1f) / (fill - 1f)
        val progress = 0.5f - kotlin.math.sin(kotlin.math.asin(1f - 2f * fraction) / 3f)
        return 1f + progress * (FILL_START - 1f)
    }

    // Start a new gesture on either edge of the stop so it responds immediately.
    private fun position(): Float = when {
        start != fill -> origin * travel
        travel >= 1f -> FREE_START * travel
        else -> FILL_START * travel
    }

    fun update(factor: Float): Float {
        if (factor.isFinite() && factor > 0f) travel *= factor
        if (travel == 1f) return start
        if (!staged) {
            travel = travel.coerceIn(0.9f / start, (MAX_ZOOM + 0.1f) / start)
            return start * travel
        }
        val raw = position()
        val x = raw.coerceIn(0.95f, FREE_START * (MAX_ZOOM + 0.1f) / fill)
        travel *= x / raw
        return when {
            x <= 1f -> x
            x < FILL_START -> {
                val progress = (x - 1f) / (FILL_START - 1f)
                val eased = progress * progress * (3f - 2f * progress)
                1f + (fill - 1f) * eased
            }
            x <= FREE_START -> fill
            else -> fill * (x / FREE_START)
        }
    }

    fun release(scale: Float): Float = when {
        !staged -> snapScale(scale, fill)
        scale < fill -> if (scale < (1f + fill) / 2f) 1f else fill
        else -> snapScale(scale, fill)
    }
}

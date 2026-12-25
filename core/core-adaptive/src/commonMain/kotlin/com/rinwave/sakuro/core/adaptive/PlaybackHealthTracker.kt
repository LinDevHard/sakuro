package com.rinwave.sakuro.core.adaptive

import com.rinwave.sakuro.core.model.PlaybackHealth
import com.rinwave.sakuro.core.player.DebugStats
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Computes [PlaybackHealth] from [DebugStats] snapshots: the share of dropped frames
 * over the window between snapshots relative to the expected frame count (fps × time).
 * Fed into the adaptive controller (docs/architecture.md §5).
 */
internal class PlaybackHealthTracker(
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {

    private var lastMark: TimeMark? = null
    private var lastDroppedTotal = 0

    fun update(stats: DebugStats): PlaybackHealth {
        val previousMark = lastMark
        lastMark = timeSource.markNow()

        val droppedDelta = (stats.droppedFrames - lastDroppedTotal).coerceAtLeast(0)
        lastDroppedTotal = stats.droppedFrames

        val elapsedMs = previousMark?.elapsedNow()?.inWholeMilliseconds ?: return PlaybackHealth()
        val fps = stats.videoFps?.takeIf { it > 0f } ?: DEFAULT_FPS
        val expectedFrames = fps * elapsedMs / 1000f
        if (expectedFrames <= 0f) return PlaybackHealth()

        return PlaybackHealth(
            droppedFramePercent = (droppedDelta / expectedFrames * 100f).coerceIn(0f, 100f),
        )
    }

    fun reset() {
        lastMark = null
        lastDroppedTotal = 0
    }

    private companion object {
        const val DEFAULT_FPS = 24f
    }
}

package com.rinwave.sakuro.engine.media3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi

/** Where playback is inside a live stream's window. */
@OptIn(UnstableApi::class)
internal class LiveWindow(private val player: Player) {
    private val window = Timeline.Window()

    /** Wall-clock time of the window start (HLS PROGRAM-DATE-TIME / DASH availability), if known. */
    fun startEpochMs(): Long? {
        if (!player.isCurrentMediaItemLive) return null
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return null
        return timeline.getWindow(player.currentMediaItemIndex, window)
            .windowStartTimeMs.takeIf { it != C.TIME_UNSET }
    }

    fun targetOffsetMs(): Long? {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return null
        return timeline.getWindow(player.currentMediaItemIndex, window)
            .liveConfiguration?.targetOffsetMs?.takeIf { it != C.TIME_UNSET }
    }

    /** How far playback trails the live edge beyond the stream's own target latency. */
    fun behindMs(): Long {
        if (!player.isCurrentMediaItemLive) return 0L
        val offset = player.currentLiveOffset.takeIf { it != C.TIME_UNSET } ?: return 0L
        return (offset - (targetOffsetMs() ?: 0L)).coerceAtLeast(0L)
    }

    /** Watching back in a live DVR window (more than the badge's tolerance behind the edge). */
    fun watchingDvr(): Boolean =
        player.isCurrentMediaItemSeekable && behindMs() > DVR_BEHIND_THRESHOLD_MS

    private companion object {
        const val DVR_BEHIND_THRESHOLD_MS = 3_000L
    }
}

package com.rinwave.sakuro.engine.mpv

import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState

/** A snapshot of the mpv event flags from which [PlaybackStatus] is derived. */
internal data class MpvPlaybackFlags(
    val fileLoaded: Boolean = false,
    val paused: Boolean = true,
    val pausedForCache: Boolean = false,
    val eofReached: Boolean = false,
) {
    /** Before the file is loaded, the engine's load and end-of-file handling drive the status. */
    fun applyTo(state: PlayerState): PlayerState {
        if (!fileLoaded) return state
        val status = when {
            eofReached -> PlaybackStatus.ENDED
            pausedForCache -> PlaybackStatus.BUFFERING
            else -> PlaybackStatus.READY
        }
        return state.copy(status = status, isPlaying = !paused && !eofReached && !pausedForCache)
    }
}

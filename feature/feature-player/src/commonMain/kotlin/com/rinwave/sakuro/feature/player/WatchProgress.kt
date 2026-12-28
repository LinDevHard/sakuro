package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Offers to continue an unfinished video and keeps its position in the history. */
internal class WatchProgress(
    private val uri: String,
    resumeAtOnce: Boolean,
    private val history: PlaybackHistoryStore,
    private val engine: PlayerEngine,
    private val scope: CoroutineScope,
    /** Whether the user sees the player, so answering the question may start playback. */
    private val mayPlay: () -> Boolean,
) {
    private val savedPosition = history.entry(uri)?.resumePositionMs ?: 0L
    private val session = PlaybackSessionState(savedPosition).apply {
        if (resumeAtOnce && awaitingChoice) chooseResume(continueWatching = true)
    }

    /** Where the video can continue from while the question is on screen. */
    val resumePosition: StateFlow<Long?>
        field = MutableStateFlow(savedPosition.takeIf { session.awaitingChoice })

    /** Playback starts later: after the answer, or once the saved position can be reached. */
    val awaitingStart: Boolean get() = session.hasPendingResume

    fun start() {
        scope.launch {
            engine.state.collect {
                applyPendingResume()
                save()
            }
        }
    }

    fun chooseResume(continueWatching: Boolean) {
        session.chooseResume(continueWatching)
        if (!continueWatching) history.clear(uri)
        resumePosition.value = null
        applyPendingResume()
    }

    fun save(force: Boolean = false) {
        session.checkpoint(engine.state.value, force)?.let {
            history.record(uri, it.positionMs, it.durationMs)
        }
    }

    fun shouldAdvance(state: PlayerState, enabled: Boolean, hasNext: Boolean): Boolean =
        session.shouldAdvance(state.status, enabled, hasNext) && !state.liveEnded

    private fun applyPendingResume() {
        session.takePendingSeek(engine.state.value)?.let { target ->
            if (engine.state.value.isSeekable) engine.seekTo(target)
            if (mayPlay()) engine.play()
        }
    }
}

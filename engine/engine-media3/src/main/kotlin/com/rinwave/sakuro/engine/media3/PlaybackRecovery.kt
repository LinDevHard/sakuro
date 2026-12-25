package com.rinwave.sakuro.engine.media3

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.StreamUrl
import com.rinwave.sakuro.core.player.PlaybackError
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Failures of the player: what is retried without the user, and what is reported. */
@OptIn(UnstableApi::class)
@Suppress("LongParameterList")
internal class PlaybackRecovery(
    private val player: Player,
    private val state: MutableStateFlow<PlayerState>,
    private val network: NetworkAvailability,
    private val live: LiveWindow,
    private val hevcFallback: HevcFallback,
    private val scope: CoroutineScope,
    /** The current item is (or was) a live stream. */
    private val isLive: () -> Boolean,
    /** Sets the item again at a position, without preparing it. */
    private val reopenAt: (MediaSource, Long) -> Unit,
) {
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0

    /** The player has recovered: the next failure starts counting from zero. */
    fun onReady() {
        reconnectAttempt = 0
    }

    fun onError(error: PlaybackException, media: MediaSource?) {
        if (error is ExoPlaybackException && retryHevc(error, media)) return
        val classified = StreamErrorClassifier.classify(error)
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            // Fell behind the live window (long pause or a stall): jump back to the live edge.
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        val autoRetry = media != null &&
            StreamUrl.usesNetwork(media.uri) &&
            StreamErrorClassifier.isAutoRetryable(classified.kind) &&
            reconnectAttempt < StreamErrorClassifier.MAX_RECONNECT_ATTEMPTS
        if (autoRetry) {
            scheduleReconnect()
        } else {
            fail(classified)
        }
    }

    /** Drops a scheduled retry; the attempts made so far still count. */
    fun cancelPending() {
        reconnectJob?.cancel()
    }

    fun reset() {
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempt = 0
        state.update { it.copy(reconnectAttempt = 0, waitingForNetwork = false) }
    }

    fun fail(error: PlaybackError) {
        reset()
        state.update { it.copy(status = PlaybackStatus.ERROR, error = error, errorMessage = error.code) }
    }

    private fun retryHevc(error: ExoPlaybackException, media: MediaSource?): Boolean {
        if (media == null) return false
        val eligible = error.rendererFormat?.canUseHevcFallback() == true
        if (!hevcFallback.retry(error.rendererName, error.errorCode, eligible)) return false
        // Recreate the media period so track mapping runs again without the failed codec.
        reopenAt(media, player.currentPosition)
        player.prepare()
        return true
    }

    private fun scheduleReconnect() {
        reconnectAttempt++
        val attempt = reconnectAttempt
        state.update {
            it.copy(
                status = PlaybackStatus.BUFFERING,
                error = null,
                reconnectAttempt = attempt,
                maxReconnectAttempts = StreamErrorClassifier.MAX_RECONNECT_ATTEMPTS,
                waitingForNetwork = !network.online.value,
            )
        }
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(StreamErrorClassifier.reconnectDelayMs(attempt))
            if (!network.online.value) {
                // Offline time does not count against the attempts: wait for any network.
                state.update { it.copy(waitingForNetwork = true) }
                network.online.first { it }
                state.update { it.copy(waitingForNetwork = false) }
            }
            // After an outage a live position is usually outside the window: go to the edge,
            // unless the viewer was deliberately watching back in a DVR window.
            if (isLive() && !live.watchingDvr()) player.seekToDefaultPosition()
            player.prepare()
        }
    }
}

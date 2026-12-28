package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.episodeOf
import com.rinwave.sakuro.core.media.isSeries
import com.rinwave.sakuro.core.media.neighboursOf
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.settings.SakuroSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal const val UP_NEXT_COUNTDOWN_MS = 5_000L

/** The next video in the folder, offered when the current one ends. */
internal data class UpNext(
    val video: VideoItem,
    /** Seconds until autoplay opens it; null when it waits for a tap. */
    val secondsLeft: Int?,
)

/** The videos around the current one in its folder, and what happens when it ends. */
@Suppress("LongParameterList")
internal class PlaybackQueue(
    private val media: MediaSource,
    /** Set when the video lies on a saved network server. */
    private val networkMedia: NetworkMediaUri?,
    private val network: NetworkRepository,
    /** The videos of a local video's folder. */
    private val localFolder: suspend () -> List<VideoItem>,
    private val history: PlaybackHistoryStore,
    private val settings: SakuroSettings,
    private val engine: PlayerEngine,
    private val scope: CoroutineScope,
    /** Whether the end of this video may start [PlaybackSessionState.shouldAdvance]'s countdown. */
    private val shouldAdvance: (state: PlayerState, enabled: Boolean, hasNext: Boolean) -> Boolean,
    private val open: (VideoItem) -> Unit,
) {
    /** The next video is another episode of the series that this folder holds. */
    private val continuesSeries = MutableStateFlow(false)

    /** The user's choice; without one, a series goes on by itself and other videos do not. */
    val autoPlayNext: StateFlow<Boolean> = combine(history.autoPlayNext, continuesSeries) { chosen, series ->
        chosen ?: series
    }.stateIn(scope, SharingStarted.Eagerly, history.autoPlayNext.value ?: false)
    val nextVideo: StateFlow<VideoItem?>
        field = MutableStateFlow<VideoItem?>(null)
    val previousVideo: StateFlow<VideoItem?>
        field = MutableStateFlow<VideoItem?>(null)

    /** The end-of-video card: what plays next and, with autoplay, the countdown before it does. */
    val upNext: StateFlow<UpNext?>
        field = MutableStateFlow<UpNext?>(null)
    private var countdown: Job? = null

    /** Set by the screen, which knows how much time the user needs to act. */
    var countdownMs: Long = UP_NEXT_COUNTDOWN_MS

    /** Finds the neighbours and, on a server, the subtitle files that belong to this video. */
    fun load() {
        scope.launch {
            val folder = networkMedia?.let { network.listOrEmpty(it.serverId, it.parentPath) }.orEmpty()
            val videos = if (networkMedia == null) localFolder() else folder.videosNextTo(networkMedia)
            val neighbours = videos.neighboursOf(media.uri)
            val current = videos.find { it.uri == media.uri }
            continuesSeries.value = videos.isSeries() && neighbours.next.isSameSeriesAs(current)
            nextVideo.value = neighbours.next
            previousVideo.value = neighbours.previous
            if (networkMedia != null) {
                val language = settings.subtitlePreferences.value.preferredLanguage
                engine.addExternalSubtitles(network.subtitlesFor(networkMedia, folder, language))
            }
        }
    }

    /** Begins offering the next video at the end and in the system media controls. */
    fun start() {
        scope.launch {
            combine(engine.state, nextVideo, autoPlayNext) { state, next, enabled ->
                if (shouldAdvance(state, enabled, next != null)) next else null
            }.collect { next ->
                if (next != null) startCountdown(next)
            }
        }
        // Without autoplay the end card still offers the next video; leaving the end hides it.
        scope.launch {
            combine(
                engine.state.map { it.status == PlaybackStatus.ENDED && !it.liveEnded }.distinctUntilChanged(),
                nextVideo,
            ) { ended, next -> if (ended) next else null }
                .collect { next ->
                    if (next == null) {
                        countdown?.cancel()
                        upNext.value = null
                    } else if (upNext.value?.video != next) {
                        upNext.value = UpNext(next, secondsLeft = null)
                    }
                }
        }
        scope.launch {
            combine(previousVideo, nextVideo) { previous, next -> (previous != null) to (next != null) }
                .collect { (hasPrevious, hasNext) ->
                    engine.setQueueNavigation(
                        previous = if (hasPrevious) ::playPrevious else null,
                        next = if (hasNext) ::playNext else null,
                    )
                }
        }
    }

    fun playNext() { nextVideo.value?.let(::openAdjacent) }
    fun playPrevious() { previousVideo.value?.let(::openAdjacent) }
    fun setAutoPlayNext(enabled: Boolean) = history.setAutoPlayNext(enabled)

    /** Stops the autoplay countdown; the card stays with a plain "Play" button. */
    fun cancelUpNext() {
        countdown?.cancel()
        upNext.update { it?.copy(secondsLeft = null) }
    }

    private fun VideoItem?.isSameSeriesAs(other: VideoItem?): Boolean {
        val series = this?.let { episodeOf(it.title) }?.series ?: return false
        return series == other?.let { episodeOf(it.title) }?.series
    }

    private fun startCountdown(next: VideoItem) {
        countdown?.cancel()
        countdown = scope.launch {
            for (seconds in (countdownMs / ONE_SECOND_MS).toInt() downTo 1) {
                upNext.value = UpNext(next, seconds)
                delay(ONE_SECOND_MS)
            }
            openAdjacent(next)
        }
    }

    private fun openAdjacent(video: VideoItem) {
        countdown?.cancel()
        open(video)
    }

    private companion object {
        const val ONE_SECOND_MS = 1_000L
    }
}

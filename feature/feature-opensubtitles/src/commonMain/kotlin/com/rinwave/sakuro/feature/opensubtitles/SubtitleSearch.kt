package com.rinwave.sakuro.feature.opensubtitles

import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.network.OnlineSubtitle
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.OpenSubtitlesFailure
import com.rinwave.sakuro.core.network.SubtitleFile
import com.rinwave.sakuro.core.ui.playbackTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Finds subtitles for [media] on OpenSubtitles and hands the chosen file to [attach]. */
public class SubtitleSearch internal constructor(
    private val service: OpenSubtitles,
    private val media: MediaSource,
    private val scope: CoroutineScope,
    internal val account: SubtitleAccount,
    /** Gives the file to the player and tells whether it was picked up. */
    private val attach: suspend (SubtitleFile) -> Boolean,
) {
    /** What to repeat after a failure. */
    private sealed interface Request {
        data class Search(val query: String, val language: String) : Request
        data class Download(val file: OnlineSubtitle) : Request
    }

    internal enum class Activity { SEARCH, DOWNLOAD }

    internal sealed interface Notice {
        data object NothingFound : Notice
        data class Failed(val activity: Activity, val reason: OpenSubtitlesFailure) : Notice
    }

    internal data class State(
        val open: Boolean = false,
        val query: String = "",
        val found: List<OnlineSubtitle> = emptyList(),
        /** Downloaded for this video before. */
        val cached: List<OnlineSubtitle> = emptyList(),
        val running: Activity? = null,
        val notice: Notice? = null,
    )

    internal val state: StateFlow<State>
        field = MutableStateFlow(State())

    /** The player has picked up a downloaded subtitle. */
    internal val attached: SharedFlow<Unit>
        field = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private var job: Job? = null
    private var last: Request? = null

    init {
        // Results of another key are of no use; files may be deleted in the settings.
        scope.launch {
            service.state.filterNotNull().map { it.configured }.distinctUntilChanged().drop(1)
                .collect { clearResults() }
        }
        scope.launch {
            service.state.filterNotNull().map { it.downloadsRevision }.distinctUntilChanged()
                .collect { if (state.value.open) refreshCached() }
        }
    }

    internal fun open() {
        last = null
        state.value = State(open = true, query = subtitleQuery(media.title))
        scope.launch {
            attempt { service.load() }
            refreshCached()
        }
    }

    /** Dismissing the search also gives up on a running download. */
    internal fun close() {
        job?.cancel()
        state.value = State()
    }

    internal fun setQuery(query: String) {
        state.update { it.copy(query = query) }
        clearResults()
    }

    internal fun selectLanguage(tag: String) {
        account.selectLanguage(tag)
        clearResults()
    }

    internal fun search() = run(Request.Search(state.value.query.trim(), account.language(service.state.value)))

    internal fun download(file: OnlineSubtitle) = run(Request.Download(file))

    internal fun retry() {
        last?.let(::run)
    }

    private fun run(request: Request) {
        if (state.value.running != null) return
        last = request
        val activity = if (request is Request.Search) Activity.SEARCH else Activity.DOWNLOAD
        state.update { it.copy(running = activity, notice = null) }
        job = scope.launch {
            val failure = attempt {
                when (request) {
                    is Request.Search -> find(request)
                    is Request.Download -> download(request)
                }
            }
            val failed = failure?.let { Notice.Failed(activity, it) }
            state.update { it.copy(running = null, notice = failed ?: it.notice) }
        }
    }

    private suspend fun find(request: Request.Search) {
        state.update { it.copy(found = emptyList()) }
        val found = service.search(request.query, request.language)
        state.update { it.copy(found = found, notice = if (found.isEmpty()) Notice.NothingFound else null) }
    }

    private suspend fun download(request: Request.Download) {
        val subtitle = service.download(request.file, media.uri)
        state.value = State()
        // On its own: opening the search again must not interrupt it.
        scope.launch { if (attach(subtitle)) attached.tryEmit(Unit) }
    }

    private suspend fun refreshCached() {
        attempt {
            val files = service.cached(media.uri)
            state.update { if (it.open) it.copy(cached = files) else it }
        }
    }

    private fun clearResults() {
        last = null
        state.update { it.copy(found = emptyList(), notice = null) }
    }
}

internal fun subtitleQuery(title: String): String {
    if ("://" in title) return ""
    return playbackTitle(title.substringAfterLast('/')).replace(Regex("(?i)\\.(mp4|mkv|avi|webm|m4v)$"), "")
        .replace(Regex("[._· ]+"), " ").trim()
}

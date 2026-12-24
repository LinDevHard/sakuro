package com.rinwave.sakuro.feature.network

import com.rinwave.sakuro.core.media.naturalTitleOrder
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NetworkServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class FolderSort { Name, Newest }

/** Walks the folders of one server; visited folders reopen instantly. */
internal class FolderBrowser(
    val server: NetworkServer,
    startPath: String,
    private val repository: NetworkRepository,
    private val scope: CoroutineScope,
) {
    data class State(
        val path: String,
        val folders: List<NetworkEntry> = emptyList(),
        val videos: List<NetworkEntry> = emptyList(),
        val isLoading: Boolean = true,
        val failure: RemoteFailure? = null,
        val sort: FolderSort = FolderSort.Name,
        /** What to look for in this folder; null while the search is closed. */
        val query: String? = null,
    ) {
        val isEmpty: Boolean get() = folders.isEmpty() && videos.isEmpty()
        val foundFolders: List<NetworkEntry> by lazy { folders.matching(query) }
        val foundVideos: List<NetworkEntry> by lazy { videos.matching(query) }

        /** Every word has to occur, in any order. */
        private fun List<NetworkEntry>.matching(query: String?): List<NetworkEntry> {
            val words = query.orEmpty().split(' ').filter { it.isNotEmpty() }
            return if (words.isEmpty()) this else filter { entry -> words.all { entry.name.contains(it, true) } }
        }
    }

    private val root = server.rootPath.trimEnd('/').ifEmpty { "/" }
    private val visited = mutableMapOf<String, List<NetworkEntry>>()
    private var loading: Job? = null

    private val _state = MutableStateFlow(State(startPath.trimEnd('/').ifEmpty { "/" }))
    val state: StateFlow<State> = _state.asStateFlow()

    /** Paths from the server's start folder to [path], for breadcrumbs. */
    fun trail(path: String): List<String> {
        val below = if (root == "/") path else path.removePrefix(root)
        val steps = below.split('/').filter { it.isNotEmpty() }
        return steps.runningFold(root) { parent, name -> parent.trimEnd('/') + "/" + name }
    }

    init {
        open(_state.value.path)
    }

    fun open(path: String) {
        loading?.cancel()
        val known = visited[path]
        if (known != null) {
            show(path, known)
        } else {
            _state.update { State(path, sort = it.sort) }
            load(path)
        }
    }

    /** Re-reads the folder; what is already on screen stays until the answer arrives. */
    fun refresh() {
        loading?.cancel()
        _state.update { it.copy(isLoading = true, failure = null) }
        load(_state.value.path)
    }

    /** False when already at the server's start folder. */
    fun up(): Boolean {
        val trail = trail(_state.value.path)
        if (trail.size < 2) return false
        open(trail[trail.lastIndex - 1])
        return true
    }

    fun setSort(sort: FolderSort) =
        _state.update { it.copy(sort = sort, folders = it.folders.sortedBy(sort), videos = it.videos.sortedBy(sort)) }

    /** Filters the open folder; null closes the search. Opening another folder closes it too. */
    fun search(query: String?) = _state.update { it.copy(query = query) }

    fun close() {
        loading?.cancel()
    }

    private fun load(path: String) {
        loading = scope.launch {
            try {
                val entries = repository.list(server.id, path)
                visited[path] = entries
                show(path, entries)
            } catch (error: RemoteMediaException) {
                visited -= path
                _state.update { State(path, isLoading = false, failure = error.failure, sort = it.sort) }
            }
        }
    }

    private fun show(path: String, entries: List<NetworkEntry>) = _state.update {
        State(
            path = path,
            folders = entries.filter { entry -> entry.isDirectory }.sortedBy(it.sort),
            videos = entries.filter { entry -> entry.isVideo }.sortedBy(it.sort),
            isLoading = false,
            sort = it.sort,
            query = it.query.takeIf { _ -> it.path == path },
        )
    }

    private fun List<NetworkEntry>.sortedBy(sort: FolderSort): List<NetworkEntry> {
        val byName = compareBy<NetworkEntry, String>(naturalTitleOrder) { it.name }
        return sortedWith(
            when (sort) {
                FolderSort.Name -> byName
                FolderSort.Newest -> compareByDescending<NetworkEntry> { it.modifiedEpochMs }.then(byName)
            },
        )
    }
}

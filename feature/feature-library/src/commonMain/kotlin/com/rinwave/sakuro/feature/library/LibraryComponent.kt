package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.FOLDER_OTHER
import com.rinwave.sakuro.core.media.LibraryEvents
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.LibrarySort
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.VideoSection
import com.rinwave.sakuro.core.media.WatchStatus
import com.rinwave.sakuro.core.media.toFolders
import com.rinwave.sakuro.core.media.toSections
import com.rinwave.sakuro.core.media.visibleVideos
import com.rinwave.sakuro.core.ui.componentScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

public class LibraryComponent internal constructor(
    componentContext: ComponentContext,
    private val mediaLibrary: MediaLibrary,
    private val preferences: LibraryPreferencesStore,
    history: PlaybackHistoryStore,
    private val onOutput: (LibraryOutput) -> Unit,
) : ComponentContext by componentContext {

    internal enum class Tab { Videos, Folders }

    internal data class State(
        val catalog: CatalogPreferences = CatalogPreferences(),
        val allHidden: Boolean = false,
        val isLoading: Boolean = true,
        val tab: Tab = Tab.Videos,
        val sortOrder: SortOrder = SortOrder(),
        /** The opened folder (drill-down) or null at the top level. */
        val openFolder: String? = null,
        /** Sections of the Videos tab or of the opened folder's content. */
        val sections: List<VideoSection> = emptyList(),
        /** Folders of the Folders tab. */
        val folders: List<VideoFolder> = emptyList(),
    ) {
        val isEmpty: Boolean get() = sections.isEmpty() && folders.isEmpty()
    }

    private val scope = componentScope()

    private var allItems: List<VideoItem> = emptyList()
    private var loadedOnce = false

    internal val state: StateFlow<State>
        field = MutableStateFlow(
            State(
                tab = if (preferences.startsInFolders()) Tab.Folders else Tab.Videos,
                catalog = preferences.catalog.value,
                sortOrder = preferences.sortOrder.value,
            ),
        )
    internal val progress = history.entries
    internal val recentUris = history.recentUnfinishedUris

    /** The system back button exits an opened folder to the top level. */
    private val backCallback = BackCallback(isEnabled = false) { onBack() }

    private var watched = emptySet<String>()

    /** Conflated: refreshes requested during a scan add up to one more scan after it. */
    private val reloadRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        preferences.rememberTab(state.value.tab == Tab.Folders)
        scope.launch {
            preferences.catalog.collect { catalog ->
                val current = state.value
                val next = current.copy(catalog = catalog)
                val reorganize = catalog.hideWatched != current.catalog.hideWatched ||
                    catalog.groupByDate != current.catalog.groupByDate
                emit(if (reorganize) rebuild(next) else next)
            }
        }
        scope.launch {
            progress.map { entries -> entries.filterValues { it.status == WatchStatus.Watched }.keys }
                .distinctUntilChanged().collect {
                    watched = it
                    if (state.value.catalog.hideWatched) emit(rebuild(state.value))
                }
        }
        backHandler.register(backCallback)
        reload()
        scope.launch {
            reloadRequests.consumeEach { rescan() }
        }
        // Live updates: a ContentObserver / re-opening the library triggers a scan.
        scope.launch {
            LibraryEvents.refreshRequests.collect { reload() }
        }
    }

    /** Manual refresh: asks the system to re-index storage, then re-reads the library. */
    internal fun refresh() {
        mediaLibrary.requestSystemRescan()
        reload()
    }

    /** Re-reads the library in the background, one scan at a time so that results stay in order. */
    private fun reload() {
        reloadRequests.trySend(Unit)
    }

    /** isLoading only on the first load. */
    private suspend fun rescan() {
        if (!loadedOnce) emit(state.value.copy(isLoading = true))
        allItems = mediaLibrary.scan()
        loadedOnce = true
        emit(rebuild(state.value.copy(isLoading = false)))
    }

    internal fun changeView(view: CatalogView) = preferences.updateCatalog { it.copy(view = view) }

    internal fun selectTab(tab: Tab) {
        if (tab == state.value.tab && state.value.openFolder == null) return
        preferences.rememberTab(tab == Tab.Folders)
        emit(rebuild(state.value.copy(tab = tab, openFolder = null)))
    }

    internal fun openFolder(name: String) {
        emit(rebuild(state.value.copy(tab = Tab.Folders, openFolder = name)))
    }

    /** From an opened folder — back to the list. */
    internal fun onBack() {
        if (state.value.openFolder == null) return
        emit(rebuild(state.value.copy(openFolder = null)))
    }

    internal fun setSortField(field: LibrarySort) =
        applySort(SortOrder(field, field.defaultDescending))

    internal fun toggleSortDirection() = state.value.sortOrder.let {
        applySort(it.copy(descending = !it.descending))
    }

    private fun applySort(order: SortOrder) {
        preferences.setSortOrder(order)
        emit(rebuild(state.value.copy(sortOrder = order)))
    }

    private fun emit(new: State) {
        backCallback.isEnabled = new.openFolder != null
        state.value = new
    }

    /** Rebuilds the sections/folders view from [allItems] for the current state. */
    private fun rebuild(base: State): State {
        val order = base.sortOrder
        val visible = allItems.visibleVideos(base.catalog.hideWatched, watched)
        val folderItems = base.openFolder?.let { name ->
            visible.filter { it.folderName.ifBlank { FOLDER_OTHER } == name }
        }
        return base.copy(
            allHidden = allItems.isNotEmpty() && (folderItems ?: visible).isEmpty() && base.catalog.hideWatched,
            sections = when {
                folderItems != null -> folderItems.toSections(order, groupByDate = base.catalog.groupByDate)
                base.tab == Tab.Videos -> visible.toSections(order, groupByDate = base.catalog.groupByDate)
                else -> emptyList()
            },
            folders = if (base.tab == Tab.Folders && base.openFolder == null) {
                visible.toFolders(order)
            } else {
                emptyList()
            },
        )
    }

    internal fun onVideoClick(item: VideoItem) = onOutput(LibraryOutput.OpenVideo(item.uri, item.title))

    internal fun onFilePicked(uri: String, title: String) = onOutput(LibraryOutput.OpenVideo(uri, title))

    internal fun openNetwork() = onOutput(LibraryOutput.OpenNetwork)

    internal fun openSettings() = onOutput(LibraryOutput.OpenSettings)
}

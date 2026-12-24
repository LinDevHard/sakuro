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
import com.rinwave.sakuro.core.ui.HomeSection
import com.rinwave.sakuro.core.ui.componentScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
        /** A refresh the user asked for is running. */
        val isRefreshing: Boolean = false,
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

    private val _state = MutableStateFlow(
        State(
            tab = if (preferences.startsInFolders()) Tab.Folders else Tab.Videos,
            catalog = preferences.catalog.value,
            sortOrder = preferences.sortOrder.value,
        ),
    )
    internal val state: StateFlow<State> = _state.asStateFlow()
    internal val progress = history.entries
    internal val recentUris = history.recentUnfinishedUris

    /** The system back button exits an opened folder to the top level. */
    private val backCallback = BackCallback(isEnabled = false) { onBack() }

    private var watched = emptySet<String>()

    init {
        preferences.rememberTab(_state.value.tab == Tab.Folders)
        scope.launch {
            preferences.catalog.collect { catalog ->
                val current = _state.value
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
                    if (_state.value.catalog.hideWatched) emit(rebuild(_state.value))
                }
        }
        backHandler.register(backCallback)
        reload()
        // Live updates: a ContentObserver / re-opening the library triggers a scan.
        scope.launch {
            LibraryEvents.refreshRequests.collect { reload() }
        }
    }

    /** Manual refresh: asks the system to re-index storage, then re-reads the library. */
    internal fun refresh() {
        if (_state.value.isRefreshing) return
        emit(_state.value.copy(isRefreshing = true))
        mediaLibrary.requestSystemRescan()
        scope.launch {
            scan()
            // A scan can end within a frame; the indicator needs time to show and settle.
            delay(REFRESH_FEEDBACK_MS)
            emit(_state.value.copy(isRefreshing = false))
        }
    }

    /** Re-reads the library from MediaStore in the background (isLoading only on the first load). */
    private fun reload() {
        scope.launch {
            if (!loadedOnce) emit(_state.value.copy(isLoading = true))
            scan()
        }
    }

    private suspend fun scan() {
        allItems = mediaLibrary.scan()
        loadedOnce = true
        emit(rebuild(_state.value.copy(isLoading = false)))
    }

    internal fun changeView(view: CatalogView) = preferences.updateCatalog { it.copy(view = view) }

    /** Shows [section]: one of the library's own tabs, or the network through the host. */
    public fun openSection(section: HomeSection): Unit = when (section) {
        HomeSection.Videos -> selectTab(Tab.Videos)
        HomeSection.Folders -> selectTab(Tab.Folders)
        HomeSection.Network -> onOutput(LibraryOutput.OpenNetwork)
    }

    private fun selectTab(tab: Tab) {
        if (tab == _state.value.tab && _state.value.openFolder == null) return
        preferences.rememberTab(tab == Tab.Folders)
        emit(rebuild(_state.value.copy(tab = tab, openFolder = null)))
    }

    internal fun openFolder(name: String) {
        emit(rebuild(_state.value.copy(tab = Tab.Folders, openFolder = name)))
    }

    /** From an opened folder — back to the list. */
    internal fun onBack() {
        if (_state.value.openFolder == null) return
        emit(rebuild(_state.value.copy(openFolder = null)))
    }

    internal fun setSortField(field: LibrarySort) =
        applySort(SortOrder(field, field.defaultDescending))

    internal fun toggleSortDirection() = _state.value.sortOrder.let {
        applySort(it.copy(descending = !it.descending))
    }

    private fun applySort(order: SortOrder) {
        preferences.setSortOrder(order)
        emit(rebuild(_state.value.copy(sortOrder = order)))
    }

    private fun emit(new: State) {
        backCallback.isEnabled = new.openFolder != null
        _state.value = new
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

    internal fun openSettings() = onOutput(LibraryOutput.OpenSettings)

    private companion object {
        const val REFRESH_FEEDBACK_MS = 400L
    }
}

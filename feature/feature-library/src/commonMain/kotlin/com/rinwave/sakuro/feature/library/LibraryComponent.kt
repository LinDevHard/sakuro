package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** The folder the user is in; the [name] is kept for the title while its videos load. */
@Serializable
internal data class OpenFolder(val key: String, val name: String)

public class LibraryComponent internal constructor(
    componentContext: ComponentContext,
    private val mediaLibrary: MediaLibrary,
    private val preferences: LibraryPreferencesStore,
    history: PlaybackHistoryStore,
    private val onOutput: (LibraryOutput) -> Unit,
) : ComponentContext by componentContext {

    internal data class State(
        val catalog: CatalogPreferences = CatalogPreferences(),
        val allHidden: Boolean = false,
        val isLoading: Boolean = true,
        /** A refresh the user asked for is running. */
        val isRefreshing: Boolean = false,
        val tab: LibraryTab = LibraryTab.Videos,
        val sortOrder: SortOrder = SortOrder(),
        /** The opened folder (drill-down) or null at the top level. */
        val openFolder: OpenFolder? = null,
        /** Sections of the Videos tab or of the opened folder's content. */
        val sections: List<VideoSection> = emptyList(),
        /** Folders of the Folders tab. */
        val folders: List<VideoFolder> = emptyList(),
    ) {
        val isEmpty: Boolean get() = sections.isEmpty() && folders.isEmpty()
    }

    /** Where the user was, for when the system restores the app; a fresh start follows the settings. */
    @Serializable
    private data class SavedLocation(val tab: LibraryTab, val openFolder: OpenFolder?)

    private val scope = componentScope()

    private var allItems: List<VideoItem> = emptyList()
    private var loadedOnce = false

    private val restored = stateKeeper.consume(KEY_LOCATION, SavedLocation.serializer())

    internal val state: StateFlow<State>
        field = MutableStateFlow(
            State(
                tab = restored?.tab ?: if (preferences.startsInFolders()) LibraryTab.Folders else LibraryTab.Videos,
                openFolder = restored?.openFolder,
                catalog = preferences.catalog.value,
                sortOrder = preferences.sortOrder.value,
            ),
        )

    /** The tab on screen. Opening a folder also switches to [LibraryTab.Folders]. */
    public val tab: StateFlow<LibraryTab> =
        state.map { it.tab }.stateIn(scope, SharingStarted.Eagerly, state.value.tab)

    internal val progress = history.entries
    internal val recentUris = history.recentUnfinishedUris

    /** The system back button exits an opened folder to the top level. */
    private val backCallback = BackCallback(isEnabled = state.value.openFolder != null) { onBack() }

    private var watched = emptySet<String>()

    /** Conflated: reloads requested during a scan add up to one more scan after it. */
    private val reloadRequests = Channel<Unit>(Channel.CONFLATED)

    /** One scan at a time, so that a slow old scan cannot replace a newer list. */
    private val scanLock = Mutex()

    init {
        stateKeeper.register(KEY_LOCATION, SavedLocation.serializer()) {
            state.value.let { SavedLocation(it.tab, it.openFolder) }
        }
        preferences.rememberTab(state.value.tab == LibraryTab.Folders)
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
            reloadRequests.consumeEach {
                if (!loadedOnce) emit(state.value.copy(isLoading = true))
                scan()
            }
        }
        // Live updates: a ContentObserver / re-opening the library triggers a scan.
        scope.launch {
            LibraryEvents.refreshRequests.collect { reload() }
        }
    }

    /** Manual refresh: asks the system to re-index storage, then re-reads the library. */
    internal fun refresh() {
        if (state.value.isRefreshing) return
        emit(state.value.copy(isRefreshing = true))
        mediaLibrary.requestSystemRescan()
        scope.launch {
            scan()
            // A scan can end within a frame; the indicator needs time to show and settle.
            delay(REFRESH_FEEDBACK_MS)
            emit(state.value.copy(isRefreshing = false))
        }
    }

    /** Re-reads the library from MediaStore in the background (isLoading only on the first load). */
    private fun reload() {
        reloadRequests.trySend(Unit)
    }

    private suspend fun scan() = scanLock.withLock {
        allItems = mediaLibrary.scan()
        loadedOnce = true
        emit(rebuild(state.value.copy(isLoading = false)))
    }

    internal fun changeView(view: CatalogView) = preferences.updateCatalog { it.copy(view = view) }

    /** Shows [tab] at its top level, leaving an opened folder. */
    public fun openTab(tab: LibraryTab) {
        if (tab == state.value.tab && state.value.openFolder == null) return
        preferences.rememberTab(tab == LibraryTab.Folders)
        emit(rebuild(state.value.copy(tab = tab, openFolder = null)))
    }

    internal fun openFolder(folder: OpenFolder) {
        emit(rebuild(state.value.copy(tab = LibraryTab.Folders, openFolder = folder)))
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
        val folderItems = base.openFolder?.let { folder ->
            visible.filter { it.folderKey == folder.key }
        }
        return base.copy(
            allHidden = allItems.isNotEmpty() && (folderItems ?: visible).isEmpty() && base.catalog.hideWatched,
            sections = when {
                folderItems != null -> folderItems.toSections(order, groupByDate = base.catalog.groupByDate)
                base.tab == LibraryTab.Videos -> visible.toSections(order, groupByDate = base.catalog.groupByDate)
                else -> emptyList()
            },
            folders = if (base.tab == LibraryTab.Folders && base.openFolder == null) {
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
        const val KEY_LOCATION = "library_location_v2"
        const val REFRESH_FEEDBACK_MS = 400L
    }
}

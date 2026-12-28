package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.LibraryEvents
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.LibrarySort
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.VideoSection
import com.rinwave.sakuro.core.media.WatchStatus
import com.rinwave.sakuro.core.media.nextToWatch
import com.rinwave.sakuro.core.ui.componentScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** The folder the user is in; the [name] is kept for the title while its videos load. */
@Serializable
internal data class OpenFolder(val key: String, val name: String)

public class LibraryComponent internal constructor(
    componentContext: ComponentContext,
    private val mediaCatalog: MediaCatalogRepository,
    private val preferences: LibraryPreferencesStore,
    history: PlaybackHistoryStore,
    private val folderChoices: FolderChoicesStore,
    /** Runs the sorting and grouping. */
    private val organizeOn: CoroutineDispatcher,
    private val onOutput: (LibraryOutput) -> Unit,
) : ComponentContext by componentContext {

    internal data class State(
        val catalog: CatalogPreferences = CatalogPreferences(),
        val allHidden: Boolean = false,
        val isLoading: Boolean = true,
        /** A refresh the user asked for is running. */
        val isRefreshing: Boolean = false,
        val tab: LibraryTab = LibraryTab.Videos,
        /** The order on screen: the opened folder's or the library's. */
        val sortOrder: SortOrder = SortOrder(),
        /** The opened folder (drill-down) or null at the top level. */
        val openFolder: OpenFolder? = null,
        /** Sections of the Videos tab or of the opened folder's content. */
        val sections: List<VideoSection> = emptyList(),
        /** What to continue with in the opened folder. */
        val nextToWatch: VideoItem? = null,
        /** Folders of the Folders tab. */
        val folders: List<VideoFolder> = emptyList(),
    ) {
        val isEmpty: Boolean get() = sections.isEmpty() && folders.isEmpty()
    }

    /** Where the user was, for when the system restores the app; a fresh start follows the settings. */
    @Serializable
    private data class SavedLocation(val tab: LibraryTab, val openFolder: OpenFolder?)

    private val scope = componentScope()

    /** Null until the first scan ends. */
    private var allItems: List<VideoItem>? = null
    private var organized = OrganizedLibrary()
    private var organizing: Job? = null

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
                emit(current.copy(catalog = catalog))
                val contentChanges = catalog.hideWatched != current.catalog.hideWatched ||
                    catalog.groupByDate != current.catalog.groupByDate
                if (contentChanges) reorganize()
            }
        }
        scope.launch {
            progress.map { entries -> entries.filterValues { it.status == WatchStatus.Watched }.keys }
                .distinctUntilChanged().collect {
                    watched = it
                    if (state.value.catalog.hideWatched) reorganize()
                }
        }
        scope.launch {
            progress.collect { emit(state.value.copy(nextToWatch = nextToWatch(state.value.openFolder))) }
        }
        backHandler.register(backCallback)
        reload()
        scope.launch {
            reloadRequests.consumeEach { scan() }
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
        mediaCatalog.requestSystemRescan()
        scope.launch {
            scan()
            // A scan can end within a frame; the indicator needs time to show and settle.
            delay(REFRESH_FEEDBACK_MS)
            emit(state.value.copy(isRefreshing = false))
        }
    }

    /** Re-reads the library in the background. */
    private fun reload() {
        reloadRequests.trySend(Unit)
    }

    private suspend fun scan() = scanLock.withLock {
        // A failed scan says nothing about the videos: keep the ones already known.
        allItems = mediaCatalog.refresh() ?: allItems.orEmpty()
        reorganize()
    }

    internal fun changeView(view: CatalogView) = preferences.updateCatalog { it.copy(view = view) }

    /** Shows [tab] at its top level, leaving an opened folder. */
    public fun openTab(tab: LibraryTab) {
        if (tab == state.value.tab && state.value.openFolder == null) return
        preferences.rememberTab(tab == LibraryTab.Folders)
        show(state.value.copy(tab = tab, openFolder = null))
    }

    internal fun openFolder(folder: OpenFolder) {
        show(state.value.copy(tab = LibraryTab.Folders, openFolder = folder))
    }

    /** From an opened folder — back to the list. */
    internal fun onBack() {
        if (state.value.openFolder == null) return
        show(state.value.copy(openFolder = null))
    }

    internal fun setSortField(field: LibrarySort) =
        applySort(SortOrder(field, field.defaultDescending))

    internal fun toggleSortDirection() = state.value.sortOrder.let {
        applySort(it.copy(descending = !it.descending))
    }

    /** Inside a folder the choice is for that folder only. */
    private fun applySort(order: SortOrder) {
        val folder = state.value.openFolder
        if (folder == null) {
            preferences.setSortOrder(order)
        } else {
            folderChoices.update(folder.key) { it.copy(sort = order) }
        }
        emit(state.value.copy(sortOrder = order))
        reorganize()
    }

    private fun emit(new: State) {
        backCallback.isEnabled = new.openFolder != null
        state.value = new
    }

    /** Sorts and groups [allItems] in the background, then shows them; a newer call replaces an unfinished one. */
    private fun reorganize() {
        val items = allItems ?: return
        organizing?.cancel()
        organizing = scope.launch {
            val order = preferences.sortOrder.value
            val catalog = state.value.catalog
            val watchedNow = watched
            organized = withContext(organizeOn) {
                items.organize(order, catalog, watchedNow) { folderChoices.choicesFor(it).sort }
            }
            show(state.value.copy(isLoading = false))
        }
    }

    /** Emits [base] with the part of [organized] that belongs to its tab and folder. */
    private fun show(base: State) {
        val folder = base.openFolder
        val sections = when {
            folder != null -> organized.folderSections[folder.key].orEmpty()
            base.tab == LibraryTab.Videos -> organized.sections
            else -> emptyList()
        }
        val folders = if (base.tab == LibraryTab.Folders && folder == null) organized.folders else emptyList()
        emit(
            base.copy(
                allHidden = organized.hidesWatched && sections.isEmpty() && folders.isEmpty(),
                sortOrder = folder?.let { organized.folderOrders[it.key] } ?: preferences.sortOrder.value,
                sections = sections,
                nextToWatch = nextToWatch(folder),
                folders = folders,
            ),
        )
    }

    private fun nextToWatch(folder: OpenFolder?): VideoItem? =
        folder?.let { organized.folderVideos[it.key] }?.nextToWatch(progress.value)

    /** The "Continue" button of a folder. */
    internal fun onContinue(item: VideoItem) =
        onOutput(LibraryOutput.OpenVideo(item.uri, item.title, resume = true))

    internal fun onVideoClick(item: VideoItem) = onOutput(LibraryOutput.OpenVideo(item.uri, item.title))

    internal fun onFilePicked(uri: String, title: String) = onOutput(LibraryOutput.OpenVideo(uri, title))

    internal fun openSettings() = onOutput(LibraryOutput.OpenSettings)

    private companion object {
        const val KEY_LOCATION = "library_location_v2"
        const val REFRESH_FEEDBACK_MS = 400L
    }
}

package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.backhandler.BackHandler
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.StateKeeper
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.LibrarySort
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.core.media.VideoItem
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry()
    private val outputs = mutableListOf<LibraryOutput>()
    private var videos: List<VideoItem>? = listOf(video("1", "Movies"))
    private var rescans = 0
    private val history = PlaybackHistoryStore(MapSettings())
    private val folderChoices = FolderChoicesStore(MapSettings())
    private val preferences = LibraryPreferencesStore(MapSettings())
    private val movies = OpenFolder("Movies", "Movies")

    private val library = object : MediaLibrary {
        override suspend fun scan() = videos
        override suspend fun folderOf(uri: String) = error("The library screen reads everything")
        override fun requestSystemRescan() {
            rescans++
        }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun video(id: String, folder: String) =
        VideoItem(id, "$id.mp4", "content://$id", durationMs = 60_000, folderName = folder)

    private fun component(state: StateKeeper? = null, back: BackHandler? = null) = LibraryComponent(
        DefaultComponentContext(lifecycle, stateKeeper = state, backHandler = back),
        MediaCatalogRepository(library),
        preferences,
        history,
        folderChoices,
        dispatcher,
        outputs::add,
    ).also { lifecycle.resume() }

    @Test
    fun theHostSeesTheTabThatIsOnScreen() {
        val component = component()
        assertEquals(LibraryTab.Videos, component.tab.value)
        component.openTab(LibraryTab.Folders)
        assertEquals(LibraryTab.Folders, component.tab.value)
        component.openTab(LibraryTab.Videos)
        component.openFolder(movies)
        assertEquals(LibraryTab.Folders, component.tab.value)
    }

    @Test
    fun openingTheFoldersTabLeadsOutOfAnOpenFolder() {
        val component = component()
        component.openFolder(movies)
        component.openTab(LibraryTab.Folders)
        assertNull(component.state.value.openFolder)
        assertEquals(listOf("Movies"), component.state.value.folders.map { it.name })
    }

    @Test
    fun aRestoredAppReturnsToTheOpenFolder() {
        val before = StateKeeperDispatcher()
        component(before).openFolder(movies)

        val back = BackDispatcher()
        val component = component(StateKeeperDispatcher(before.save()), back)
        assertEquals(movies, component.state.value.openFolder)
        assertEquals(listOf("1"), component.state.value.sections.flatMap { it.items }.map { it.id })
        assertTrue(back.back())
        assertNull(component.state.value.openFolder)
        assertEquals(LibraryTab.Folders, component.tab.value)
    }

    @Test
    fun anOpenFolderOffersTheNextEpisodeEvenWhenWatchedOnesAreHidden() {
        videos = (4..7).map { video("$it", "Show") } + video("8", "Other")
        preferences.updateCatalog { it.copy(hideWatched = true) }
        history.record("content://4", 60_000, 60_000)
        val component = component()
        assertNull(component.state.value.nextToWatch)

        component.openFolder(OpenFolder("Show", "Show"))
        assertEquals("5", component.state.value.nextToWatch?.id)

        history.record("content://5", 60_000, 60_000)
        assertEquals("6", component.state.value.nextToWatch?.id)
        history.record("content://7", 30_000, 60_000)
        val next = assertNotNull(component.state.value.nextToWatch)
        component.onContinue(next)
        assertEquals(listOf<LibraryOutput>(LibraryOutput.OpenVideo("content://7", "7.mp4", resume = true)), outputs)

        component.onBack()
        assertNull(component.state.value.nextToWatch)
    }

    private fun LibraryComponent.shown() = state.value.sections.flatMap { it.items }.map { it.id }

    /** Copied to the device in order, so the newest is the last one. */
    private fun videosByDate(folder: String, vararg ids: String) =
        ids.mapIndexed { index, id -> video(id, folder).copy(dateAddedEpochSec = index.toLong()) }

    @Test
    fun aSeriesGoesFromTheFirstEpisodeWhileOtherFoldersFollowTheLibrary() {
        videos = videosByDate("Show", "Show 1", "Show 2", "Show 10") + videosByDate("Camera", "a", "b")
        val component = component()
        assertEquals(LibrarySort.DateAdded, component.state.value.sortOrder.field)

        component.openFolder(OpenFolder("Show", "Show"))
        assertEquals(listOf("Show 1", "Show 2", "Show 10"), component.shown())
        assertEquals(SortOrder(LibrarySort.Name, descending = false), component.state.value.sortOrder)

        component.openFolder(OpenFolder("Camera", "Camera"))
        assertEquals(listOf("b", "a"), component.shown())
    }

    @Test
    fun sortingInsideAFolderStaysInThatFolder() {
        videos = videosByDate("Show", "Show 1", "Show 2") + videosByDate("Other show", "Other 1", "Other 2")
        component().run {
            openFolder(OpenFolder("Show", "Show"))
            toggleSortDirection()
            assertEquals(listOf("Show 2", "Show 1"), shown())
        }
        assertEquals(SortOrder(), preferences.sortOrder.value)

        val restarted = component()
        restarted.openFolder(OpenFolder("Show", "Show"))
        assertEquals(listOf("Show 2", "Show 1"), restarted.shown())
        restarted.openFolder(OpenFolder("Other show", "Other show"))
        assertEquals(listOf("Other 1", "Other 2"), restarted.shown())

        restarted.openTab(LibraryTab.Videos)
        assertEquals(SortOrder(), restarted.state.value.sortOrder)
        restarted.setSortField(LibrarySort.Size)
        assertEquals(LibrarySort.Size, preferences.sortOrder.value.field)
        restarted.openFolder(OpenFolder("Show", "Show"))
        assertEquals(listOf("Show 2", "Show 1"), restarted.shown())
    }

    @Test
    fun foldersWithTheSameNameOpenSeparately() {
        videos = listOf(
            video("1", "DCIM").copy(folderId = "phone"),
            video("2", "DCIM").copy(folderId = "card"),
        )
        val component = component()
        component.openFolder(OpenFolder("card", "DCIM"))
        assertEquals(listOf("2"), component.state.value.sections.flatMap { it.items }.map { it.id })
    }

    @Test
    fun aFailedScanKeepsTheVideosAlreadyShown() = runTest(dispatcher) {
        val component = component()
        videos = null
        component.refresh()
        advanceUntilIdle()
        assertEquals(listOf("1"), component.state.value.sections.flatMap { it.items }.map { it.id })
        assertFalse(component.state.value.isRefreshing)
    }

    @Test
    fun aFailedFirstScanEndsLoadingAndTheNextOneRecovers() = runTest(dispatcher) {
        videos = null
        val component = component()
        assertFalse(component.state.value.isLoading)
        assertTrue(component.state.value.isEmpty)
        videos = listOf(video("1", "Movies"))
        component.refresh()
        advanceUntilIdle()
        assertEquals(listOf("1"), component.state.value.sections.flatMap { it.items }.map { it.id })
    }

    @Test
    fun refreshRescansOnceAndShowsNewVideos() = runTest(dispatcher) {
        val component = component()
        videos = videos.orEmpty() + video("2", "Camera")
        component.refresh()
        assertTrue(component.state.value.isRefreshing)
        component.refresh()
        advanceUntilIdle()
        assertFalse(component.state.value.isRefreshing)
        assertEquals(1, rescans)
        assertEquals(setOf("1", "2"), component.state.value.sections.flatMap { it.items }.map { it.id }.toSet())
    }
}

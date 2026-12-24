package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.ui.HomeSection
import com.rinwave.sakuro.feature.library.LibraryComponent.Tab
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val lifecycle = LifecycleRegistry()
    private val outputs = mutableListOf<LibraryOutput>()
    private var videos = listOf(video("1", "Movies"))
    private var rescans = 0

    private val library = object : MediaLibrary {
        override suspend fun scan() = videos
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

    private fun component() = LibraryComponent(
        DefaultComponentContext(lifecycle),
        library,
        LibraryPreferencesStore(MapSettings()),
        PlaybackHistoryStore(MapSettings()),
        outputs::add,
    ).also { lifecycle.resume() }

    @Test
    fun theDockSwitchesTabsAndAsksTheHostForTheNetwork() {
        val component = component()
        component.openSection(HomeSection.Folders)
        assertEquals(Tab.Folders, component.state.value.tab)
        component.openSection(HomeSection.Network)
        assertEquals(Tab.Folders, component.state.value.tab)
        assertEquals(listOf<LibraryOutput>(LibraryOutput.OpenNetwork), outputs)
    }

    @Test
    fun foldersInTheDockLeadsOutOfAnOpenFolder() {
        val component = component()
        component.openFolder("Movies")
        component.openSection(HomeSection.Folders)
        assertNull(component.state.value.openFolder)
        assertEquals(listOf("Movies"), component.state.value.folders.map { it.name })
    }

    @Test
    fun refreshRescansOnceAndShowsNewVideos() = runTest(dispatcher) {
        val component = component()
        videos = videos + video("2", "Camera")
        component.refresh()
        assertTrue(component.state.value.isRefreshing)
        component.refresh()
        advanceUntilIdle()
        assertFalse(component.state.value.isRefreshing)
        assertEquals(1, rescans)
        assertEquals(setOf("1", "2"), component.state.value.sections.flatMap { it.items }.map { it.id }.toSet())
    }
}

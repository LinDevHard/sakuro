package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.media.LibraryEvents
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.MediaLibrary
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import com.rinwave.sakuro.core.media.VideoItem
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryScanOrderTest {

    private val lifecycle = LifecycleRegistry()

    @AfterTest
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    @Test
    fun aSlowOldScanDoesNotReplaceANewerOne() = runTest {
        val library = NumberedScans(durationsMs = listOf(100, 10))
        val component = component(library)
        runCurrent()

        component.refresh()
        advanceUntilIdle()

        assertEquals(listOf("scan 2"), component.titles())
        assertFalse(component.state.value.isLoading)
    }

    @Test
    fun aBurstOfReloadsEndsWithOneMoreScan() = runTest {
        val library = NumberedScans(durationsMs = listOf(100, 10))
        val component = component(library)
        runCurrent()

        repeat(5) {
            LibraryEvents.requestRefresh()
            runCurrent()
        }
        advanceUntilIdle()

        assertEquals(2, library.scans)
        assertEquals(listOf("scan 2"), component.titles())
    }

    private fun TestScope.component(library: MediaLibrary): LibraryComponent {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        lifecycle.resume()
        return LibraryComponent(
            componentContext = DefaultComponentContext(lifecycle),
            mediaLibrary = library,
            preferences = LibraryPreferencesStore(MapSettings()),
            history = PlaybackHistoryStore(MapSettings()),
            onOutput = {},
        )
    }

    private fun LibraryComponent.titles() = state.value.sections.flatMap { it.items }.map { it.title }

    /** Every scan finds one video named after the scan's number. */
    private class NumberedScans(private val durationsMs: List<Long>) : MediaLibrary {
        var scans = 0
            private set

        override suspend fun scan(): List<VideoItem> {
            val number = ++scans
            delay(durationsMs.getOrElse(number - 1) { durationsMs.last() })
            return listOf(VideoItem(id = "1", title = "scan $number", uri = "file:///1.mp4", durationMs = 1_000))
        }
    }
}

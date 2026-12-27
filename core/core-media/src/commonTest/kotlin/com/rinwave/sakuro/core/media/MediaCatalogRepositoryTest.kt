package com.rinwave.sakuro.core.media

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MediaCatalogRepositoryTest {

    private val library = CountingLibrary()
    private val catalog = MediaCatalogRepository(library)

    private fun video(uri: String, folder: String) = VideoItem(uri, uri, uri, 100_000, folderId = folder)

    @Test
    fun aFolderComesFromTheLastScan() = runTest {
        library.videos = listOf(video("a1", "a"), video("b1", "b"), video("a2", "a"))
        catalog.refresh()

        assertEquals(listOf("a1", "a2"), catalog.folderOf("a1").map { it.uri })
        assertEquals(0, library.folderReads)
    }

    @Test
    fun withoutAScanOnlyTheFolderIsRead() = runTest {
        library.videos = listOf(video("a1", "a"), video("b1", "b"))

        assertEquals(listOf("a1"), catalog.folderOf("a1").map { it.uri })
        assertEquals(0, library.scans)
    }

    @Test
    fun aChangeInTheLibraryMakesTheScanOutdated() = runTest {
        library.videos = listOf(video("a1", "a"))
        catalog.refresh()
        library.videos += video("a2", "a")
        LibraryEvents.requestRefresh()

        assertEquals(listOf("a1", "a2"), catalog.folderOf("a1").map { it.uri })
    }

    @Test
    fun aChangeDuringTheScanMakesItOutdated() = runTest {
        library.videos = listOf(video("a1", "a"))
        library.afterScan = {
            library.videos += video("a2", "a")
            LibraryEvents.requestRefresh()
        }
        catalog.refresh()

        assertEquals(listOf("a1", "a2"), catalog.folderOf("a1").map { it.uri })
    }

    @Test
    fun aFailedScanKeepsTheLastResult() = runTest {
        library.videos = listOf(video("a1", "a"), video("a2", "a"))
        catalog.refresh()
        library.fails = true

        assertNull(catalog.refresh())
        assertEquals(listOf("a1", "a2"), catalog.folderOf("a1").map { it.uri })
        assertEquals(0, library.folderReads)
    }

    @Test
    fun aWebLinkHasNoFolderAndStartsNoScan() = runTest {
        library.videos = listOf(video("a1", "a"))

        assertEquals(emptyList(), catalog.folderOf("https://example.com/a1.mp4"))
        assertEquals(0, library.scans)
    }

    private class CountingLibrary : MediaLibrary {
        var videos = emptyList<VideoItem>()
        var afterScan = {}
        var fails = false
        var scans = 0
        var folderReads = 0

        override suspend fun scan(): List<VideoItem>? {
            scans++
            return if (fails) null else videos.also { afterScan() }
        }

        override suspend fun folderOf(uri: String): List<VideoItem> {
            folderReads++
            return videos.folderOf(uri)
        }
    }
}

package com.rinwave.sakuro.feature.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkProtocol
import com.rinwave.sakuro.core.network.NetworkServer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FolderBrowserTest {

    private val server = NetworkServer("1", "NAS", NetworkProtocol.SMB, "nas", rootPath = "/Media")
    private val repository = FakeRepository().apply {
        folders["/Media"] = listOf(
            file("/Media/Episode 10.mkv", 1), file("/Media/episode 2.mkv", 3), file("/Media/notes.txt"),
            NetworkEntry("Movies", "/Media/Movies", isDirectory = true),
        )
        folders["/Media/Movies"] = listOf(file("/Media/Movies/a.mp4"))
    }

    private fun file(path: String, modified: Long = 0) =
        NetworkEntry(path.substringAfterLast('/'), path, isDirectory = false, modifiedEpochMs = modified)

    @Test
    fun showsFoldersAndVideosInNaturalOrder() = runTest(UnconfinedTestDispatcher()) {
        val browser = FolderBrowser(server, "/Media", repository, backgroundScope)
        assertEquals(listOf("Movies"), browser.state.value.folders.map { it.name })
        assertEquals(listOf("episode 2.mkv", "Episode 10.mkv"), browser.state.value.videos.map { it.name })

        browser.setSort(FolderSort.Newest)
        browser.open("/Media/Movies")
        browser.up()
        assertEquals(FolderSort.Newest, browser.state.value.sort)
        assertEquals("episode 2.mkv", browser.state.value.videos.first().name)
    }

    @Test
    fun staysInsideTheServersStartFolderAndReopensVisitedOnes() = runTest(UnconfinedTestDispatcher()) {
        val browser = FolderBrowser(server, "/Media", repository, backgroundScope)
        browser.open("/Media/Movies")
        assertEquals(listOf("/Media", "/Media/Movies"), browser.trail("/Media/Movies"))
        assertTrue(browser.up())
        assertFalse(browser.up())
        assertEquals(listOf("/Media", "/Media/Movies"), repository.listed)

        browser.refresh()
        assertEquals("/Media", repository.listed.last())
        assertEquals(3, repository.listed.size)
    }

    @Test
    fun reportsAFailureAndRecovers() = runTest(UnconfinedTestDispatcher()) {
        repository.listError = RemoteMediaException(RemoteFailure.UNREACHABLE)
        val browser = FolderBrowser(server, "/Media", repository, backgroundScope)
        assertEquals(RemoteFailure.UNREACHABLE, browser.state.value.failure)
        repository.listError = null
        browser.refresh()
        assertEquals(null, browser.state.value.failure)
        assertEquals(2, browser.state.value.videos.size)
    }

    @Test
    fun trailsFromTheTopOfTheServer() = runTest(UnconfinedTestDispatcher()) {
        val browser = FolderBrowser(server.copy(rootPath = "/"), "/", repository, backgroundScope)
        assertEquals(listOf("/"), browser.trail("/"))
        assertEquals(listOf("/", "/Media", "/Media/Movies"), browser.trail("/Media/Movies"))
    }

    @Test
    fun searchesTheOpenFolderByWords() = runTest(UnconfinedTestDispatcher()) {
        val browser = FolderBrowser(server, "/Media", repository, backgroundScope)
        browser.search("10 EPISODE")
        assertEquals(listOf("Episode 10.mkv"), browser.state.value.foundVideos.map { it.name })
        assertEquals(emptyList(), browser.state.value.foundFolders)

        browser.refresh()
        assertEquals("10 EPISODE", browser.state.value.query)

        browser.search("mov")
        browser.open("/Media/Movies")
        assertEquals(null, browser.state.value.query)
        browser.up()
        assertEquals(null, browser.state.value.query)
        assertEquals(2, browser.state.value.foundVideos.size)
    }
}

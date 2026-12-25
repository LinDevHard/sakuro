package com.rinwave.sakuro.feature.opensubtitles

import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.network.OnlineSubtitle
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.OpenSubtitlesException
import com.rinwave.sakuro.core.network.OpenSubtitlesFailure
import com.rinwave.sakuro.core.network.OpenSubtitlesState
import com.rinwave.sakuro.core.network.SubtitleDownload
import com.rinwave.sakuro.core.network.SubtitleFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SubtitleSearchTest {

    private val service = FakeService()
    private val attached = mutableListOf<SubtitleFile>()

    private fun search(test: TestScope): SubtitleSearch {
        val account = SubtitleAccount(service, test.backgroundScope, { "ru" }, { "en" })
        val media = MediaSource("content://1", "Show.S01E03.mkv")
        return SubtitleSearch(service, media, test.backgroundScope, account) { attached.add(it) }
    }

    private fun run(block: suspend TestScope.(SubtitleSearch) -> Unit) =
        runTest(UnconfinedTestDispatcher()) { block(search(this).apply { open() }) }

    @Test
    fun searchesForTheVideoInThePreferredLanguage() = run { search ->
        assertEquals("Show S01E03", search.state.value.query)

        search.search()

        assertEquals("Show S01E03" to "ru", service.searched)
        assertEquals(service.found, search.state.value.found)
        assertNull(search.state.value.running)
    }

    @Test
    fun nothingFoundIsNotAFailure() = run { search ->
        service.found = emptyList()
        search.search()
        assertEquals(SubtitleSearch.Notice.NothingFound, search.state.value.notice)
    }

    @Test
    fun aFailedDownloadCanBeRetried() = run { search ->
        service.failure = OpenSubtitlesFailure.FAILED
        search.download(OnlineSubtitle(1))

        val failed = SubtitleSearch.Notice.Failed(SubtitleSearch.Activity.DOWNLOAD, OpenSubtitlesFailure.FAILED)
        assertEquals(failed, search.state.value.notice)
        assertTrue(attached.isEmpty())

        service.failure = null
        search.retry()

        assertEquals(listOf(SubtitleFile("file:///1.srt", "One")), attached)
        assertFalse(search.state.value.open)
    }

    @Test
    fun dismissingTheSearchCancelsTheDownload() = run { search ->
        val gate = CompletableDeferred<Unit>()
        service.gate = gate
        search.download(OnlineSubtitle(1))
        assertEquals(SubtitleSearch.Activity.DOWNLOAD, search.state.value.running)

        search.close()
        gate.complete(Unit)

        assertTrue(attached.isEmpty())
        assertEquals(SubtitleSearch.State(), search.state.value)
    }

    @Test
    fun anotherLanguageOrKeyDropsTheResults() = run { search ->
        search.search()
        search.selectLanguage("ja")
        assertTrue(search.state.value.found.isEmpty())

        search.search()
        assertEquals("ja", service.searched?.second)
        search.account.removeKey()
        assertTrue(search.state.value.found.isEmpty())
    }

    @Test
    fun filesDeletedInTheSettingsLeaveTheOpenSearch() = run { search ->
        assertEquals(listOf(OnlineSubtitle(9)), search.state.value.cached)
        search.account.open()

        search.account.delete(search.account.state.value.downloads)

        assertTrue(search.state.value.cached.isEmpty())
        assertTrue(search.account.state.value.downloads.isEmpty())
        assertFalse(search.account.state.value.downloadsBusy)
    }

    @Test
    fun aRefusedSignInIsReportedAndClearedByTheNextTry() = run { search ->
        service.failure = OpenSubtitlesFailure.DENIED
        search.account.signIn("me", "wrong")
        assertEquals(OpenSubtitlesFailure.DENIED, search.account.state.value.signInFailure)

        service.failure = null
        search.account.signIn("me", "right")

        assertNull(search.account.state.value.signInFailure)
        assertFalse(search.account.state.value.signingIn)
    }

    private class FakeService : OpenSubtitles {
        override val state = MutableStateFlow<OpenSubtitlesState?>(null)
        var found = listOf(OnlineSubtitle(1), OnlineSubtitle(2))
        var searched: Pair<String, String>? = null
        var failure: OpenSubtitlesFailure? = null
        var gate: CompletableDeferred<Unit>? = null
        private var files = listOf(9L)

        private suspend fun answer() {
            gate?.await()
            failure?.let { throw OpenSubtitlesException(it) }
        }

        override suspend fun load() {
            if (state.value == null) state.value = OpenSubtitlesState(configured = true)
        }

        override suspend fun saveKey(key: String) = state.update { it?.copy(configured = true) }

        override suspend fun removeKey() = state.update { it?.copy(configured = false) }

        override fun selectLanguage(tag: String) = state.update { it?.copy(language = tag) }

        override suspend fun signIn(user: String, password: String) = answer()

        override fun signOut() = Unit

        override suspend fun search(query: String, language: String): List<OnlineSubtitle> {
            answer()
            searched = query to language
            return found
        }

        override suspend fun download(subtitle: OnlineSubtitle, mediaUri: String): SubtitleFile {
            answer()
            return SubtitleFile("file:///${subtitle.id}.srt", "One")
        }

        override suspend fun cached(mediaUri: String) = files.map { OnlineSubtitle(it) }

        override suspend fun downloads() = files.map { SubtitleDownload(it, "$it", 1) }

        override suspend fun delete(ids: Collection<Long>) {
            files = files - ids.toSet()
            state.update { it?.copy(downloadsRevision = it.downloadsRevision + 1) }
        }
    }
}

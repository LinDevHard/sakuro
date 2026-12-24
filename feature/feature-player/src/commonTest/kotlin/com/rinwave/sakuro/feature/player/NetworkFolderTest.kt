package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.model.RemoteMediaStream
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.NetworkServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkFolderTest {

    /** Built from file paths; a folder named `Locked` cannot be read. */
    private class Tree(private vararg val files: String) : NetworkRepository {
        override val servers = MutableStateFlow(emptyList<NetworkServer>())
        override suspend fun check(server: NetworkServer, password: String?) = Unit
        override suspend fun save(server: NetworkServer, password: String?) = Unit
        override suspend fun remove(serverId: String) = Unit
        override fun canRead(uri: String) = false
        override fun open(uri: String, position: Long): RemoteMediaStream = error("not used")

        override suspend fun list(serverId: String, path: String): List<NetworkEntry> {
            if (path.endsWith("Locked Subs")) throw RemoteMediaException(RemoteFailure.ACCESS_DENIED)
            val base = path.trimEnd('/') + "/"
            return files.filter { it.startsWith(base) }.map { it.removePrefix(base) }
                .groupBy { it.substringBefore('/') }
                .map { (name, below) -> NetworkEntry(name, base + name, isDirectory = below.any { '/' in it }) }
        }
    }

    private suspend fun Tree.subtitles(path: String, language: String = ""): List<String> {
        val video = NetworkMediaUri("id", path)
        return subtitlesFor(video, listOrEmpty("id", video.parentPath), language).map { it.title }
    }

    @Test
    fun takesEverythingForTheOnlyVideo() = runTest {
        val tree = Tree("/M/Movie.mkv", "/M/Subs/2_English.srt", "/M/Subs/3_Russian.srt")
        assertEquals(listOf("Subs/3_Russian.srt", "Subs/2_English.srt"), tree.subtitles("/M/Movie.mkv", "ru"))
    }

    @Test
    fun doesNotGuessAmongEpisodes() = runTest {
        val tree = Tree("/S/E1.mkv", "/S/E2.mkv", "/S/Subs/E1.srt", "/S/Subs/E2.srt", "/S/Subs/notes.srt")
        assertEquals(listOf("Subs/E1.srt"), tree.subtitles("/S/E1.mkv"))
    }

    @Test
    fun looksIntoFoldersOfEpisodesAndTranslators() = runTest {
        val perEpisode = Tree("/S/E1.mkv", "/S/E2.mkv", "/S/Subs/E1/2_English.srt", "/S/Subs/E2/2_English.srt")
        assertEquals(listOf("Subs/E2/2_English.srt"), perEpisode.subtitles("/S/E2.mkv"))

        val perGroup = Tree("/S/E1.mkv", "/S/E2.mkv", "/S/E1.srt", "/S/Rus Subs/A/E1.ass", "/S/Rus Subs/B/E1.ass")
        assertEquals(setOf("E1.srt", "Rus Subs/A/E1.ass", "Rus Subs/B/E1.ass"), perGroup.subtitles("/S/E1.mkv").toSet())
    }

    @Test
    fun anUnreadableFolderCostsNothingElse() = runTest {
        val tree = Tree("/M/Movie.mkv", "/M/Movie.srt", "/M/Locked Subs/a.srt")
        assertEquals(listOf("Movie.srt"), tree.subtitles("/M/Movie.mkv"))
    }
}

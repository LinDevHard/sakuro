package com.rinwave.sakuro.core.network

import kotlin.test.Test
import kotlin.test.assertEquals

class SidecarSubtitlesTest {

    private fun folder(vararg names: String) = names.map { NetworkEntry(it, "/$it", isDirectory = false) }

    private fun List<NetworkEntry>.names() = map { it.name }

    @Test
    fun putsThePreferredLanguageFirstThenUntagged() {
        val files = folder("Movie.en.srt", "Movie.mkv", "movie.ru.forced.ass", "Movie.srt")
        assertEquals(
            listOf("movie.ru.forced.ass", "Movie.srt", "Movie.en.srt"),
            files.sidecarSubtitles("Movie.mkv", "ru").names(),
        )
        assertEquals("Movie.srt", files.sidecarSubtitles("Movie.mkv", "").names().first())
    }

    @Test
    fun doesNotMixUpNeighbouringEpisodes() {
        val files = folder("Show 1.srt", "Show 10.srt", "Show 1.5.srt")
        assertEquals(listOf("Show 10.srt"), files.sidecarSubtitles("Show 10.mkv", "").names())
        assertEquals("Show 1.srt", files.sidecarSubtitles("Show 1.mkv", "").names().first())
    }
}

package com.rinwave.sakuro.core.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextToWatchTest {
    private val watched = PlaybackProgress(100_000, 100_000)
    private val started = PlaybackProgress(50_000, 100_000)
    private val glanced = PlaybackProgress(1_000, 100_000)

    private fun video(title: String) = VideoItem(title, title, title, 100_000)

    private fun next(titles: List<String>, vararg history: Pair<String, PlaybackProgress>) =
        titles.shuffled().map(::video).nextToWatch(linkedMapOf(*history))?.title

    private val show = (1..12).map { "[Group] Show - ${it.toString().padStart(2, '0')} [1080p].mkv" }

    @Test
    fun afterAWatchedEpisodeComesTheNextOne() {
        assertEquals(show[5], next(show, show[4] to watched))
        assertEquals("Show 10.mkv", next((1..12).map { "Show $it.mkv" }, "Show 9.mkv" to watched))
    }

    @Test
    fun theEpisodePlayedLastWinsEvenIfAnEarlierOneIsUnfinished() {
        assertEquals(show[4], next(show, show[7] to started, show[4] to started))
        assertEquals(show[5], next(show, show[1] to started, show[4] to watched))
    }

    @Test
    fun episodesAlreadyWatchedAndAccidentalOpeningsAreSkipped() {
        assertEquals(show[6], next(show, show[5] to watched, show[4] to watched))
        assertEquals(show[5], next(show, show[4] to watched, show[9] to glanced))
    }

    @Test
    fun nothingIsOfferedBeforeTheFirstEpisodeAndAfterTheLast() {
        assertNull(next(show))
        assertNull(next(show, "elsewhere.mkv" to started))
        assertNull(next(show, show[11] to watched))
    }

    @Test
    fun aWatchedVideoLeadsOnlyToItsOwnSeries() {
        assertNull(next(listOf("Film A.mkv", "Film B.mkv"), "Film A.mkv" to watched))
        assertNull(next(listOf("Alpha - 03.mkv", "Beta - 04.mkv"), "Alpha - 03.mkv" to watched))
        assertNull(next(listOf("IMG_1234.mp4", "IMG_1235.mp4"), "IMG_1234.mp4" to watched))
        assertEquals("Film B.mkv", next(listOf("Film A.mkv", "Film B.mkv"), "Film B.mkv" to started))
    }

    @Test
    fun theNextSeasonContinuesTheSeries() {
        val titles = listOf("Show.S01E12.Finale.mkv", "Show.S02E01.Return.mkv")
        assertEquals(titles[1], next(titles, titles[0] to watched))
    }

    @Test
    fun episodesAreReadFromCommonNames() {
        mapOf(
            "[SubsPlease] Sousou no Frieren - 05v2 (1080p) [ABCD1234].mkv" to Episode("sousou no frieren", 5),
            "Show.Name.S01E07.Pilot.1080p.WEB-DL.x265.mkv" to Episode("show name", 7),
            "One Piece - 1100 [720p].mkv" to Episode("one piece", 1100),
            "Mob Psycho 100 - 03.mkv" to Episode("mob psycho 100", 3),
            "Show Episode 4.mp4" to Episode("show", 4),
            "Сериал серия 6.mkv" to Episode("сериал", 6),
            "06. Название.mkv" to Episode("", 6),
            "6.mkv" to Episode("", 6),
            "Show 06 1080p.mkv" to Episode("show", 6),
            "[Group] Show [06] [1080p].mkv" to Episode("show", 6),
            "Film.2024.1080p.mkv" to null,
            "VID_20240101_120000.mp4" to null,
            "20240101_120000.mp4" to null,
            "IMG_1234.mp4" to null,
            "Movie 720p.mkv" to null,
        ).forEach { (title, episode) -> assertEquals(episode, episodeOf(title), title) }
    }
}

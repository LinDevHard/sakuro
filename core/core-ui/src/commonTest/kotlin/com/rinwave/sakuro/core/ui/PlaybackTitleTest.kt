package com.rinwave.sakuro.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackTitleTest {
    @Test
    fun cleansEpisodeNames() {
        assertEquals("Series · S01E03 · Pilot", playbackTitle("Series.S01E03.Pilot.1080p.WEB-DL.mkv"))
        assertEquals("Series · 04", playbackTitle("[Group] Series - 04 [1080p].mkv"))
    }

    @Test
    fun leavesUncertainNamesAlone() {
        listOf("Film.2024.mp4", "Clip 123", "https://example.com/Show.S02E04.mp4").forEach {
            assertEquals(it, playbackTitle(it))
        }
    }
}

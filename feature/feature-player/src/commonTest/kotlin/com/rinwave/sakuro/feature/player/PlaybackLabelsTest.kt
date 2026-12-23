package com.rinwave.sakuro.feature.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackLabelsTest {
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

    @Test
    fun remainingTimeFollowsScrubbing() {
        assertEquals("−1:10", durationLabel(90000, 20000, true))
        assertEquals("−0:00", durationLabel(90000, 91000, true))
        assertEquals("1:30", durationLabel(90000, 20000, false))
    }
}

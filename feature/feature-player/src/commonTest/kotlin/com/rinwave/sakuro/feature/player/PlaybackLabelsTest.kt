package com.rinwave.sakuro.feature.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackLabelsTest {
    @Test
    fun remainingTimeFollowsScrubbing() {
        assertEquals("−1:10", durationLabel(90000, 20000, true))
        assertEquals("−0:00", durationLabel(90000, 91000, true))
        assertEquals("1:30", durationLabel(90000, 20000, false))
    }
}

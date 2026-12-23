package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.player.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DoubleTapSeekTest {
    private val state = PlayerState(positionMs = 5000L, durationMs = 28000L)

    @Test
    fun accumulatesBeforePlaybackPositionCatchesUp() {
        val first = state.seekStep(null, 10, 0.5f)
        val next = state.seekStep(first, 10, 0.5f)
        assertEquals(20000L, next?.totalMs)
        assertEquals(25000L, next?.targetMs)
        val back = state.seekStep(next, -10, 0.5f)
        assertEquals(10000L, back?.totalMs)
        assertEquals(15000L, back?.targetMs)
    }

    @Test
    fun clampsAtBothEndsAndRejectsUnseekableMedia() {
        val start = state.seekStep(null, -10, 0.5f)
        assertEquals(5000L, start?.totalMs)
        assertNull(state.seekStep(start, -10, 0.5f))
        assertEquals(23000L, state.seekStep(null, 30, 0.5f)?.totalMs)
        assertNull(state.copy(isSeekable = false).seekStep(null, 10, 0.5f))
    }
}

package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.feature.player.controls.scrubFraction
import com.rinwave.sakuro.feature.player.controls.timelineFraction
import kotlin.test.Test
import kotlin.test.assertEquals

class TimelineTest {
    @Test
    fun samePositionSurvivesRotationAndResizing() {
        for (width in listOf(996, 2196, 996)) {
            val inset = 24f
            val x = inset + 0.75f * (width - 2 * inset)
            assertEquals(0.75f, timelineFraction(x, width, inset))
            assertEquals(0.5f, timelineFraction(width / 2f, width, inset))
            assertEquals(0f, timelineFraction(0f, width, inset))
            assertEquals(1f, timelineFraction(width.toFloat(), width, inset))
        }
    }

    @Test
    fun liftReducesHorizontalSpeedWithoutMovingTheTarget() {
        assertEquals(0.5f, scrubFraction(0.5f, 0f, 180f))
        assertEquals(0.8f, scrubFraction(0.5f, 0.3f, 0f), 0.001f)
        assertEquals(0.53f, scrubFraction(0.5f, 0.3f, 180f), 0.001f)
        assertEquals(0.47f, scrubFraction(0.5f, -0.3f, 180f), 0.001f)
    }

    @Test
    fun dragCannotLeaveTimeline() {
        assertEquals(0f, scrubFraction(0.1f, -0.4f, -50f))
        assertEquals(1f, scrubFraction(0.9f, 0.4f, 10f))
    }
}

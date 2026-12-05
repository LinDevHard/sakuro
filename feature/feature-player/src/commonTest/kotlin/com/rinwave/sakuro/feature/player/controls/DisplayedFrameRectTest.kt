package com.rinwave.sakuro.feature.player.controls

import com.rinwave.sakuro.core.model.ScaleMode
import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayedFrameRectTest {

    @Test
    fun fitPillarboxesAWideVideoOnAWiderScreen() {
        // 16:9 video on a 2400x1080 screen: 1920 wide, centered.
        val rect = displayedFrameRect(2400f, 1080f, 1920, 1080, ScaleMode.FIT, 1f)
        assertEquals(FrameRect(240f, 0f, 1920f, 1080f), rect)
    }

    @Test
    fun fitLetterboxesInPortrait() {
        val rect = displayedFrameRect(1080f, 2400f, 1920, 1080, ScaleMode.FIT, 1f)
        assertEquals(0f, rect.left)
        assertEquals(1080f, rect.width)
        assertEquals((2400f - 607.5f) / 2f, rect.top)
    }

    @Test
    fun zoomCoversTheScreenAndCropsTheSides() {
        val rect = displayedFrameRect(1080f, 2400f, 1920, 1080, ScaleMode.ZOOM, 1f)
        assertEquals(2400f, rect.height)
        assertEquals(2400f * 16f / 9f, rect.width, 0.01f)
        assertEquals((1080f - rect.width) / 2f, rect.left, 0.01f)
    }

    @Test
    fun manualZoomScalesAroundTheCenter() {
        val rect = displayedFrameRect(2400f, 1080f, 1920, 1080, ScaleMode.FIT, 2f)
        assertEquals(3840f, rect.width)
        assertEquals(-720f, rect.left)
    }

    @Test
    fun unknownVideoSizeUsesTheContainer() {
        assertEquals(FrameRect(0f, 0f, 800f, 600f), displayedFrameRect(800f, 600f, 0, 0, ScaleMode.FIT, 1f))
    }

    @Test
    fun fractionMapsBothWaysAndClampsToTheFrame() {
        val rect = FrameRect(240f, 0f, 1920f, 1080f)
        assertEquals(0.5f, rect.fractionAt(1200f))
        assertEquals(1200f, rect.xAt(0.5f))
        assertEquals(0f, rect.fractionAt(10f))
        assertEquals(1f, rect.fractionAt(2390f))
    }
}

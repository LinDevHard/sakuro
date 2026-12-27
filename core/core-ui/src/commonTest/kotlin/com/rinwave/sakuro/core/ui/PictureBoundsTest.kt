package com.rinwave.sakuro.core.ui

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PictureBoundsTest {

    @Test
    fun wideVideoIsCentredBetweenBarsAboveAndBelow() {
        assertEquals(IntRect(0, 896, 1080, 1504), IntRect(0, 0, 1080, 2400).fit(IntSize(1920, 1080)))
    }

    @Test
    fun tallVideoIsCentredBetweenBarsAtTheSides() {
        assertEquals(IntRect(1010, 20, 1410, 820), IntRect(10, 20, 2410, 820).fit(IntSize(500, 1000)))
    }

    @Test
    fun nothingIsReportedUntilTheSizesAreKnown() {
        assertNull(IntRect(0, 0, 1080, 2400).fit(IntSize.Zero))
        assertNull(IntRect.Zero.fit(IntSize(1920, 1080)))
    }
}

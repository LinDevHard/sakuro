package com.rinwave.sakuro.feature.player

import androidx.compose.ui.graphics.Color
import com.rinwave.sakuro.core.designsystem.SakuroColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SceneAccentTest {
    private val cool = 0xff1558de.toInt()
    private val warm = 0xffff6925.toInt()
    private val base = SakuroColors.Background

    @Test
    fun panelKeepsOriginalSurfaceForNeutralScenesAndPreservesOpacity() {
        val surface = SakuroColors.SurfaceElevated.copy(alpha = 0.78f)
        assertEquals(surface, ambientSurface(surface, base, 0.6f))
        val ocean = ambientSurface(surface, sceneTint(intArrayOf(cool)), 0.6f)
        val sunset = ambientSurface(surface, sceneTint(intArrayOf(warm)), 0.6f)
        assertEquals(surface.alpha, ocean.alpha)
        assertTrue(ocean.blue > sunset.blue)
        assertTrue(sunset.red > ocean.red)
    }

    @Test
    fun warmAndCoolScenesStayDark() {
        val sunset = sceneTint(IntArray(576) { warm })
        val ocean = sceneTint(IntArray(576) { cool })
        assertTrue(sunset.red > sunset.green && sunset.green > sunset.blue)
        assertTrue(ocean.blue > ocean.green && ocean.green > ocean.red)
        assertTrue(sunset.red < 0.4f && ocean.blue < 0.4f)
        assertFalse(ocean.closeTo(sunset))
    }

    @Test
    fun ignoresLetterboxingAndNeutralSubtitles() {
        val mixed = IntArray(576) { if (it < 288) cool else if (it < 400) -1 else 0xff000000.toInt() }
        assertEquals(sceneTint(intArrayOf(cool)), sceneTint(mixed))
    }

    @Test
    fun neutralAndSparseFramesKeepBrandBackground() {
        assertEquals(base, sceneTint(intArrayOf()))
        assertEquals(base, sceneTint(intArrayOf(-1, 0xff121128.toInt(), 0x00ff0000, 0xff808181.toInt())))
        assertEquals(base, sceneTint(IntArray(576) { if (it < 20) warm else -1 }))
        assertEquals(base, sceneTint(intArrayOf(0xffff0000.toInt(), 0xff00ffff.toInt())))
        assertTrue(base.closeTo(Color(0xff150b18)))
    }
}

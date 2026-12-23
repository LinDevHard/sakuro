package com.rinwave.sakuro.feature.player.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerHudTest {
    private val zoom = PlayerHud.Zoom(1.25f, 1.78f)

    @Test
    fun zoomKeepsTwoDecimals() {
        assertEquals("1.00×", formatZoom(1f))
        assertEquals("1.05×", formatZoom(1.05f))
        assertEquals("1.25×", formatZoom(1.25f))
        assertEquals("2.00×", formatZoom(1.999f))
    }

    @Test
    fun zoomReadoutIgnoresTheElasticOverscroll() {
        assertEquals("1.00×", formatZoom(0.95f))
        assertEquals("4.00×", formatZoom(4.06f))
    }

    @Test
    fun seekDeltaIsSigned() {
        assertEquals('+', formatSeekDelta(15_000).first())
        assertEquals('−', formatSeekDelta(-15_000).first())
        assertEquals(formatSeekDelta(15_000).drop(1), formatSeekDelta(-15_000).drop(1))
    }

    @Test
    fun topSlotShowsTheMostDirectAction() {
        val seek = PlayerHud.Seek(10_000, 5_000)
        assertEquals(seek, topHud(seek, original = true, speed = 2f, zoom = zoom))
        assertEquals(PlayerHud.Original, topHud(null, original = true, speed = 2f, zoom = zoom))
        assertEquals(PlayerHud.Speed(2f), topHud(null, original = false, speed = 2f, zoom = zoom))
        assertEquals(zoom, topHud(null, original = false, speed = null, zoom = zoom))
        assertNull(topHud(null, original = false, speed = null, zoom = null))
    }

    @Test
    fun levelSwipeStaysOutOfTheTopSlot() {
        val level = PlayerHud.Level(LevelControl.VOLUME, 0.5f)
        assertEquals(zoom, topHud(level, original = false, speed = null, zoom = zoom))
    }

    @Test
    fun chevronWaveIsSeamless() {
        for (index in 0..1) {
            assertEquals(chevronAlpha(0f, index, 2), chevronAlpha(1f, index, 2), 0.001f)
        }
        assertEquals(1f, chevronAlpha(0.5f, 0, 2), 0.001f)
        assertEquals(1f, chevronAlpha(0f, 1, 2), 0.001f)
    }
}

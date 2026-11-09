package com.rinwave.sakuro.engine.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MpvColorMatrixTest {

    @Test
    fun `untagged 854x480 is forced to BT709 like Android`() {
        assertEquals("bt.709", untaggedMatrixOverride("auto", 854, 480))
        assertEquals(
            "@sakuro-colormatrix:format=colormatrix=bt.709",
            untaggedMatrixFilter("auto", 854, 480),
        )
    }

    @Test
    fun `untagged widths between 721 and 1279 at SD height become BT709`() {
        assertEquals("bt.709", untaggedMatrixOverride("auto", 960, 540))
        assertEquals("bt.709", untaggedMatrixOverride("auto", 1024, 576))
    }

    @Test
    fun `untagged portrait 576x720 is forced to BT601 like Android`() {
        // mpv guesses BT.709 (taller than 576); Android treats it as rotated PAL.
        assertEquals("bt.601", untaggedMatrixOverride("auto", 576, 720))
    }

    @Test
    fun `no override where mpv and Android already agree`() {
        assertNull(untaggedMatrixOverride("auto", 720, 480))
        assertNull(untaggedMatrixOverride("auto", 720, 576))
        assertNull(untaggedMatrixOverride("auto", 640, 360))
        assertNull(untaggedMatrixOverride("auto", 1280, 720))
        assertNull(untaggedMatrixOverride("auto", 1920, 1080))
        assertNull(untaggedMatrixOverride("auto", 3840, 2160))
        assertNull(untaggedMatrixFilter("auto", 1920, 1080))
    }

    @Test
    fun `tagged streams are never overridden`() {
        assertNull(untaggedMatrixOverride("bt.601", 854, 480))
        assertNull(untaggedMatrixOverride("bt.709", 576, 720))
        assertNull(untaggedMatrixOverride("bt.2020-ncl", 854, 480))
    }

    @Test
    fun `missing params give no override`() {
        assertNull(untaggedMatrixOverride(null, 854, 480))
        assertNull(untaggedMatrixOverride("auto", 0, 0))
    }
}

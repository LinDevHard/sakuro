package com.rinwave.sakuro.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoFileNameTest {

    private fun shown(name: String) = VideoFileName.title(name)

    @Test
    fun `drops a video extension in any case`() {
        assertEquals("Fuji Twilight [1080p]", shown("Fuji Twilight [1080p].mp4"))
        assertEquals("IMG_2043", shown("IMG_2043.MOV"))
    }

    @Test
    fun `drops only the last extension`() {
        assertEquals("show.s01e02.mkv", shown("show.s01e02.mkv.mp4"))
    }

    @Test
    fun `keeps dots that are part of the name`() {
        assertEquals("Mr. Robot", shown("Mr. Robot"))
        assertEquals("Vol. 2", shown("Vol. 2"))
    }

    @Test
    fun `keeps a name that is nothing but an extension`() {
        assertEquals(".mp4", shown(".mp4"))
        assertEquals("mp4", shown("mp4"))
    }

    @Test
    fun `tells videos from other files`() {
        assertTrue(VideoFileName.isVideo("VTS_01_1.VOB"))
        assertFalse(VideoFileName.isVideo("movie.srt"))
        assertFalse(VideoFileName.isVideo("mkv"))
    }
}

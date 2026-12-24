package com.rinwave.sakuro.core.media

import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayTitleTest {

    private fun shown(title: String) =
        VideoItem(id = "1", title = title, uri = "content://1", durationMs = 0).displayTitle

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
}

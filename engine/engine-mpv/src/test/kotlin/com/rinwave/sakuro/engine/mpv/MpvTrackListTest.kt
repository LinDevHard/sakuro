package com.rinwave.sakuro.engine.mpv

import com.rinwave.sakuro.core.player.TrackType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MpvTrackListTest {

    @Test
    fun `external subtitles retain their source and codec`() {
        val json = """[{"type":"sub","id":3,"external":true,"codec":"ass","title":"ep.ass"}]"""
        val track = parseMpvTrackList(json).single()
        assertTrue(track.external)
        assertEquals("ass", track.codec)
        assertEquals("ep.ass", track.label)
    }

    @Test
    fun `parses video, audio and subtitles from track-list`() {
        val json = """
            [
              {"id":1,"type":"video","selected":true,"codec":"h264","demux-w":1920,"demux-h":1080},
              {"id":1,"type":"audio","selected":true,"codec":"aac","lang":"jpn","demux-channel-count":2},
              {"id":2,"type":"audio","codec":"ac3","lang":"rus","title":"Дубляж","demux-channel-count":6},
              {"id":1,"type":"sub","codec":"ass","lang":"eng"}
            ]
        """.trimIndent()

        val tracks = parseMpvTrackList(json)

        assertEquals(4, tracks.size)
        assertEquals(TrackType.VIDEO, tracks[0].type)
        assertEquals("1920 × 1080", tracks[0].label)
        assertEquals("h264", tracks[0].codec)
        assertTrue(tracks[0].selected)
        assertEquals("jpn", tracks[1].language)
        assertEquals("aac", tracks[1].codec)
        assertEquals(2, tracks[1].channels)
        assertEquals("Дубляж", tracks[2].label)
        assertEquals("rus", tracks[2].language)
        assertEquals(TrackType.SUBTITLE, tracks[3].type)
        assertEquals("eng", tracks[3].language)
        assertTrue(tracks[3].label.isNotBlank())
    }

    @Test
    fun `tracks of the same type are told apart by the numeric mpv id`() {
        val json = """[{"id":1,"type":"audio"},{"id":2,"type":"audio"}]"""

        val tracks = parseMpvTrackList(json)

        assertEquals(listOf("1", "2"), tracks.map { it.id })
    }

    @Test
    fun `unknown types and junk are skipped`() {
        val json = """[{"id":1,"type":"attachment"},{"foo":"bar"},{"id":2,"type":"video"}]"""

        val tracks = parseMpvTrackList(json)

        assertEquals(1, tracks.size)
        assertEquals(TrackType.VIDEO, tracks[0].type)
    }

    @Test
    fun `non-JSON and an empty string yield an empty list`() {
        assertEquals(emptyList(), parseMpvTrackList(""))
        assertEquals(emptyList(), parseMpvTrackList("not json"))
        assertEquals(emptyList(), parseMpvTrackList("{}"))
    }
}

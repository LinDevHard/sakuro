package com.rinwave.sakuro.core.ui

import com.rinwave.sakuro.core.model.StreamFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IncomingVideoTest {
    @Test
    fun opensTypedWebMediaAndRejectsUntypedWebNavigation() {
        val url = "https://example.com/live?token=a%2Bb"
        assertEquals(StreamFormat.HLS, incomingStreamFormat("audio/x-mpegurl"))
        assertEquals(StreamFormat.DASH, incomingStreamFormat("application/dash+xml"))
        assertNull(incomingStreamFormat("text/plain"))
        assertEquals(url, incomingVideoUri(VIEW, "application/vnd.apple.mpegurl", url, null))
        assertEquals(url, incomingVideoUri(VIEW, "application/dash+xml", url, null))
        assertEquals(url, incomingVideoUri(VIEW, "video/mp4", url, null))
        assertNull(incomingVideoUri(VIEW, null, url, null))
        assertNull(incomingVideoUri(VIEW, "text/html", url, null))
        assertNull(incomingVideoUri(VIEW, "application/dash+xml", "content://provider/file", null))
    }

    @Test
    fun opensSharedOrSelectedTextWithOneExplicitLink() {
        val url = "https://example.com/watch?token=a%2Bb&quality=4k"
        assertEquals(url, incomingVideoUri(SEND, "text/plain", null, null, "My video\n$url"))
        assertEquals(url, incomingVideoUri(PROCESS_TEXT, "text/plain", null, null, "  $url  "))
        assertNull(incomingVideoUri(SEND, "text/plain", null, null, "$url https://example.org/other"))
        assertNull(incomingVideoUri(SEND, "text/plain", null, null, "example.org/watch"))
        assertNull(incomingVideoUri(SEND, "text/plain", null, null, "https://example.org/bad%ZZ"))
        assertNull(incomingVideoUri(PROCESS_TEXT, "text/plain", null, null, "file:///storage/movie.mp4"))
    }

    @Test
    fun viewUsesLocalData() {
        assertEquals("content://media/video/12", incomingVideoUri(VIEW, "video/mp4", "content://media/video/12", null))
        assertEquals("file:///storage/movie.mp4", incomingVideoUri(VIEW, null, "file:///storage/movie.mp4", null))
    }

    @Test
    fun sendUsesStreamRatherThanData() {
        assertEquals(
            "content://provider/movie",
            incomingVideoUri(SEND, "video/mkv", "file:///wrong.mp4", "content://provider/movie"),
        )
        assertNull(incomingVideoUri(SEND, "video/mp4", "file:///wrong.mp4", null))
    }

    @Test
    fun rejectsNetworkMalformedAndNonVideoInputs() {
        listOf(
            "rtsp://host/movie",
            "content:///missing",
            "file:relative",
            "file://remote/movie",
            "content://",
            "content://host/bad%ZZ",
            "content://host/a\n",
        ).forEach {
            assertNull(incomingVideoUri(VIEW, "video/mp4", it, null), it)
        }
        assertNull(incomingVideoUri(VIEW, "text/plain", "content://provider/movie", null))
        assertNull(incomingVideoUri(SEND, null, null, "content://provider/movie"))
        assertNull(
            incomingVideoUri("android.intent.action.SEND_MULTIPLE", "video/mp4", null, "content://provider/movie"),
        )
    }

    private companion object {
        const val VIEW = "android.intent.action.VIEW"
        const val PROCESS_TEXT = "android.intent.action.PROCESS_TEXT"
        const val SEND = "android.intent.action.SEND"
    }
}

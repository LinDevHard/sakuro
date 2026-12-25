package com.rinwave.sakuro.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkMediaUriTest {

    @Test
    fun roundTripsNamesThatNeedEscaping() {
        listOf("/Movies/100% real #1?.mkv", "/Аниме/第1話 a+b.mkv", "/s/🌸 file.mp4", "/share/%41.mkv").forEach { path ->
            val uri = NetworkMediaUri("a1", path)
            assertEquals(uri, NetworkMediaUri.parse(uri.toString()))
        }
    }

    @Test
    fun keepsTheExtensionReadableForContainerSniffing() {
        assertTrue(NetworkMediaUri("a1", "/dir/movie one.mkv").toString().endsWith("movie%20one.mkv"))
    }

    @Test
    fun splitsNameAndParent() {
        val uri = NetworkMediaUri("a1", "/share/Show/01.mkv")
        assertEquals("01.mkv", uri.fileName)
        assertEquals("/share/Show", uri.parentPath)
        assertEquals("/", NetworkMediaUri("a1", "/01.mkv").parentPath)
    }

    @Test
    fun rejectsForeignAndIncompleteUris() {
        listOf("https://host/a.mkv", "sakuro-net://", "sakuro-net:///a.mkv", "sakuro-net://id", "sakuro-net://id/")
            .forEach { assertNull(NetworkMediaUri.parse(it), it) }
    }

    @Test
    fun keepsBrokenEscapesAsWritten() {
        assertEquals("50%.mkv", PercentEncoding.decode("50%.mkv"))
        assertEquals("a%zz", PercentEncoding.decode("a%zz"))
    }
}

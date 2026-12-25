package com.rinwave.sakuro.engine.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PendingMpvLoadTest {
    @Test
    fun aRetryStartsWhereTheVideoStoppedAndALoadFromTheBeginning() {
        assertEquals("83.25", mpvStart(83_250))
        assertEquals("none", mpvStart(0))
    }

    @Test
    fun replacingARequestKeepsOnlyTheLatestUri() {
        val pending = PendingMpvLoad()
        pending.replace("content://files/first")
        pending.replace("content://files/second")

        assertEquals("content://files/second", pending.take())
        assertNull(pending.take())
    }

    @Test
    fun cancelledRequestCannotReachLoadFile() {
        val pending = PendingMpvLoad()
        pending.replace("content://files/video")
        pending.clear()

        assertNull(pending.take())
    }
}

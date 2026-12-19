package com.rinwave.sakuro.engine.media3

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HevcTest {
    @Test fun fallbackIsBoundedAndScopedToOneItem() {
        val fallback = HevcFallback()
        assertFalse(fallback.retry("SakuroHevcRenderer", 4003, true))
        assertFalse(fallback.retry("MediaCodecVideoRenderer", 2001, true))
        assertFalse(fallback.retry("MediaCodecVideoRenderer", 4001, false))
        assertTrue(fallback.retry("MediaCodecVideoRenderer", 4001, true))
        assertFalse(fallback.retry("MediaCodecVideoRenderer", 4003, true))
        fallback.reset()
        assertTrue(fallback.retry("MediaCodecVideoRenderer", 4003, true))
    }

    @Test fun onlyClearSdrHevc() {
        assertTrue(canDecodeHevc("video/hevc", false, false))
        assertFalse(canDecodeHevc("video/avc", false, false))
        assertFalse(canDecodeHevc("video/hevc", true, false))
        assertFalse(canDecodeHevc("video/hevc", false, true))
    }

    @Test fun preservesOrderedParameterSets() {
        val vps = byteArrayOf(0, 0, 0, 1, 64)
        val sps = byteArrayOf(0, 0, 0, 1, 66)
        assertContentEquals(vps + sps, hevcHeaders(listOf(vps, sps)))
        assertContentEquals(byteArrayOf(), hevcHeaders(emptyList()))
    }
}

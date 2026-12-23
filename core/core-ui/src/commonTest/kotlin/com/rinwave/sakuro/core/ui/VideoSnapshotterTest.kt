package com.rinwave.sakuro.core.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class VideoSnapshotterTest {
    @Test
    fun disposingAnOldSurfaceKeepsTheReplacementSampler() {
        val snapshots = VideoSnapshotter()
        val first = snapshots.register(sample = { intArrayOf(1) }) { null }
        val sample: suspend () -> IntArray? = { intArrayOf(2) }
        val second = snapshots.register(sample = sample) { null }
        first()
        assertSame(sample, snapshots.sampleScene)
        assertTrue(snapshots.available)
        second()
        assertNull(snapshots.sampleScene)
        assertFalse(snapshots.available)
    }

    @Test
    fun screenshotOnlySurfaceDoesNotSampleFullFrames() {
        val snapshots = VideoSnapshotter()
        snapshots.register(sample = { intArrayOf(1) }) { null }
        snapshots.register { error("Screenshot should not be used for sampling") }
        assertNull(snapshots.sampleScene)
    }
}

package com.rinwave.sakuro.core.detect

import com.rinwave.sakuro.core.model.ContentClass
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FrameDetectionCacheTest {

    private val settings = MapSettings()
    private val sampler = CountingSampler()
    private val anime = ContentDetection(ContentClass.ANIME, 0.8f, "frames")

    /** A new classifier over the same storage, as after an app restart. */
    private suspend fun classify() =
        FrameContentClassifier(sampler, cache = FrameDetectionCache(settings))
            .classify(ClassificationRequest(uri = "file:///video.mp4", title = "video"))
            .toList()

    @Test
    fun `an unchanged file is analyzed once`() = runTest {
        val first = classify()

        assertEquals(1, first.size)
        assertEquals(first, classify())
        assertEquals(1, sampler.samples)
    }

    @Test
    fun `a changed file is analyzed again`() = runTest {
        classify()
        sampler.stamp = "2:2"
        classify()

        assertEquals(2, sampler.samples)
    }

    @Test
    fun `a file without a stamp is not cached`() = runTest {
        sampler.stamp = null
        classify()
        classify()

        assertEquals(2, sampler.samples)
    }

    @Test
    fun `a failed read is tried again`() = runTest {
        sampler.frames = emptyList()
        classify()
        classify()

        assertEquals(2, sampler.samples)
    }

    @Test
    fun `an undecided result is remembered`() = runTest {
        val cache = FrameDetectionCache(settings)
        cache.put("a", "1", ContentDetection.UNKNOWN)

        assertEquals(ContentDetection.UNKNOWN, FrameDetectionCache(settings).get("a", "1"))
    }

    @Test
    fun `the oldest result is evicted`() = runTest {
        val cache = FrameDetectionCache(settings)
        repeat(FrameDetectionCache.MAX_ENTRIES + 1) { cache.put("file$it", "1", anime) }

        assertNull(cache.get("file0", "1"))
        assertNotNull(cache.get("file1", "1"))
    }

    @Test
    fun `damaged storage is ignored`() = runTest {
        settings.putString("frame_detections", "{broken")

        assertNull(FrameDetectionCache(settings).get("a", "1"))
    }

    private class CountingSampler : FrameSampler {
        var stamp: String? = "1:1"
        var samples = 0

        /** One flat color: clearly drawn. */
        var frames = listOf(FrameSample(8, 8, IntArray(64) { 0xFF808080.toInt() }))

        override suspend fun sample(uri: String, maxFrames: Int): List<FrameSample> {
            samples++
            return frames
        }

        override suspend fun stamp(uri: String): String? = stamp
    }
}

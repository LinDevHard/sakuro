package com.rinwave.sakuro.core.media

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackHistoryStoreTest {
    @Test
    fun statusUsesResumeBoundariesIncludingShortClips() {
        assertEquals(WatchStatus.Unwatched, PlaybackProgress(5_000, 60_000).status)
        assertEquals(WatchStatus.InProgress, PlaybackProgress(5_001, 60_000).status)
        assertEquals(WatchStatus.Watched, PlaybackProgress(55_000, 60_000).status)
        assertEquals(WatchStatus.Watched, PlaybackProgress(190_000, 200_000).status)
        assertEquals(WatchStatus.Watched, PlaybackProgress(3_000, 3_000).status)
        assertEquals(WatchStatus.Unwatched, PlaybackProgress(0, 0).status)
    }

    @Test
    fun recentUnfinishedTracksOrderEvenForIdenticalCheckpoints() {
        val settings = MapSettings()
        val store = PlaybackHistoryStore(settings)
        for (uri in listOf("a", "b", "a")) store.record(uri, 10_000, 60_000)
        store.record("new", 0, 60_000)
        assertEquals(listOf("a", "b"), store.recentUnfinishedUris.value)
        val restored = PlaybackHistoryStore(settings)
        assertEquals(listOf("a", "b"), restored.recentUnfinishedUris.value)
        restored.record("a", 60_000, 60_000)
        assertEquals(listOf("b"), restored.recentUnfinishedUris.value)
        restored.clear("b")
        assertTrue(restored.recentUnfinishedUris.value.isEmpty())
    }

    @Test
    fun restoresDistinctUrisAndPreference() {
        val settings = MapSettings()
        val store = PlaybackHistoryStore(settings)
        assertFalse(store.autoPlayNext.value)
        store.record("content://video/a|b\n雪", 30_000, 100_000)
        store.record("content://video/a/b", 40_000, 100_000)
        store.setAutoPlayNext(true)
        val restored = PlaybackHistoryStore(settings)
        assertEquals(30_000L, restored.entry("content://video/a|b\n雪")?.resumePositionMs)
        assertEquals(40_000L, restored.entry("content://video/a/b")?.positionMs)
        assertTrue(restored.autoPlayNext.value)
    }

    @Test
    fun suppressesResumeNearStartAndCompletion() {
        assertEquals(0L, PlaybackProgress(2_000, 100_000).resumePositionMs)
        assertEquals(0L, PlaybackProgress(96_000, 100_000).resumePositionMs)
        assertEquals(30_000L, PlaybackProgress(30_000, 100_000).resumePositionMs)
        assertEquals(0.3f, PlaybackProgress(30_000, 100_000).fraction)
        assertEquals(0f, PlaybackProgress(100, 0).fraction)
    }

    @Test
    fun ignoresCorruptedStorageAndInvalidRecords() {
        val settings = MapSettings()
        val store = PlaybackHistoryStore(settings)
        store.record("one", 10_000, 100_000)
        settings.keys.forEach { settings.putString(it, "corrupt") }
        val restored = PlaybackHistoryStore(settings)
        assertTrue(restored.entries.value.isEmpty())
        restored.record("bad", -1, 100)
        restored.record("bad", 10, 0)
        assertNull(restored.entry("bad"))
    }

    @Test
    fun retainsTwoHundredMostRecentlyUpdatedEntriesAcrossRecreation() {
        val settings = MapSettings()
        val store = PlaybackHistoryStore(settings)
        repeat(200) { store.record("uri:$it", 10_000, 100_000) }
        store.record("uri:0", 20_000, 100_000)
        store.record("new", 10_000, 100_000)
        val restored = PlaybackHistoryStore(settings)
        assertEquals(200, restored.entries.value.size)
        assertNull(restored.entry("uri:1"))
        assertEquals(20_000L, restored.entry("uri:0")?.positionMs)
    }

    @Test
    fun clearingIsPersistentAndPreservesPreference() {
        val settings = MapSettings()
        val store = PlaybackHistoryStore(settings)
        store.setAutoPlayNext(true)
        store.record("one", 10_000, 100_000)
        store.record("two", 10_000, 100_000)
        store.clear("one")
        assertNull(PlaybackHistoryStore(settings).entry("one"))
        store.clearAll()
        assertTrue(PlaybackHistoryStore(settings).entries.value.isEmpty())
        assertTrue(PlaybackHistoryStore(settings).autoPlayNext.value)
    }

    @Test
    fun recordingUnchangedProgressStillRefreshesRetentionOrder() {
        val store = PlaybackHistoryStore(MapSettings())
        repeat(200) { store.record("uri:$it", 10_000, 100_000) }
        store.record("uri:0", 10_000, 100_000)
        store.record("new", 10_000, 100_000)
        assertEquals(10_000L, store.entry("uri:0")?.positionMs)
        assertNull(store.entry("uri:1"))
    }

    @Test
    fun playingOneVideoLeavesTheStoredHistoryAlone() {
        val settings = MapSettings()
        val checkpoint = MapSettings()
        val store = PlaybackHistoryStore(settings, checkpoint)
        store.record("one", 10_000, 100_000)
        store.record("two", 10_000, 100_000)
        val stored = settings.toMap()

        store.record("two", 15_000, 100_000)
        store.record("two", 20_000, 100_000)

        assertEquals(stored, settings.toMap())
        assertEquals(20_000L, store.entries.value["two"]?.positionMs)
        val restored = PlaybackHistoryStore(settings, checkpoint)
        assertEquals(20_000L, restored.entry("two")?.positionMs)
        assertEquals(listOf("two", "one"), restored.recentUnfinishedUris.value)
    }

    @Test
    fun theLastPositionOfTheEarlierVideoSurvivesOpeningAnother() {
        val settings = MapSettings()
        val checkpoint = MapSettings()
        val store = PlaybackHistoryStore(settings, checkpoint)
        store.record("one", 10_000, 100_000)
        store.record("one", 30_000, 100_000)
        store.record("two", 10_000, 100_000)

        val restored = PlaybackHistoryStore(settings, checkpoint)
        assertEquals(30_000L, restored.entry("one")?.positionMs)
        assertEquals(10_000L, restored.entry("two")?.positionMs)
    }

    @Test
    fun aClearedVideoDoesNotComeBackFromItsCheckpoint() {
        val settings = MapSettings()
        val checkpoint = MapSettings()
        val store = PlaybackHistoryStore(settings, checkpoint)
        store.record("one", 10_000, 100_000)
        store.record("one", 30_000, 100_000)

        store.clear("one")
        assertNull(PlaybackHistoryStore(settings, checkpoint).entry("one"))

        store.record("one", 10_000, 100_000)
        assertEquals(10_000L, PlaybackHistoryStore(settings, checkpoint).entry("one")?.positionMs)
    }

    @Test
    fun aCheckpointLeftByAnInterruptedSaveIsIgnored() {
        val settings = MapSettings()
        val checkpoint = MapSettings()
        val store = PlaybackHistoryStore(settings, checkpoint)
        store.record("one", 10_000, 100_000)
        store.record("one", 30_000, 100_000)
        val leftover = checkpoint.toMap()
        store.record("two", 10_000, 100_000)
        leftover.forEach { (key, value) -> checkpoint.putString(key, value as String) }

        val restored = PlaybackHistoryStore(settings, checkpoint)
        assertEquals(listOf("two", "one"), restored.recentUnfinishedUris.value)
        assertEquals(30_000L, restored.entry("one")?.positionMs)
    }

    private fun MapSettings.toMap(): Map<String, Any?> = keys.associateWith { getStringOrNull(it) }
}

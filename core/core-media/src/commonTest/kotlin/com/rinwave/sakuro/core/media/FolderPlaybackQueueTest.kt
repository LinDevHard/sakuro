package com.rinwave.sakuro.core.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FolderPlaybackQueueTest {
    private fun video(name: String, folder: String = "Season", uri: String = name) =
        VideoItem(uri, name, uri, 100_000, folderName = folder)

    @Test
    fun navigatesNaturalTitleOrderWithinFolderWithoutWrapping() {
        val one = video("Episode1")
        val two = video("episode2")
        val ten = video("Episode10")
        val items = listOf(ten, video("episode3", "Other season"), two, one)
        assertEquals(two, items.neighboursOf(one.uri).next)
        assertEquals(ten, items.neighboursOf(two.uri).next)
        assertEquals(two, items.neighboursOf(ten.uri).previous)
        assertNull(items.neighboursOf(ten.uri).next)
        assertNull(items.neighboursOf(one.uri).previous)
        assertNull(items.neighboursOf("missing").next)
    }

    @Test
    fun unknownFoldersDoNotFormAQueue() {
        val items = listOf(video("a", ""), video("b", ""))
        assertNull(items.neighboursOf("a").next)
    }

    @Test
    fun folderIdentitySeparatesEqualLabels() {
        val first = video("Episode1").copy(folderId = "bucket:1")
        val different = video("Episode2").copy(folderId = "bucket:2")
        val next = video("Episode3").copy(folderId = "bucket:1")
        assertEquals(next, listOf(first, different, next).neighboursOf(first.uri).next)
        assertNull(listOf(first, different, next).neighboursOf(different.uri).previous)
    }

    @Test
    fun resolvesTiesDeterministicallyAndHandlesLargeNumbers() {
        val a = video("Episode2", uri = "a")
        val b = video("Episode2", uri = "b")
        val huge = video("Episode999999999999999999999999")
        val items = listOf(huge, b, a)
        assertEquals(b, items.neighboursOf("a").next)
        assertEquals(b, items.reversed().neighboursOf("a").next)
        assertEquals(huge, items.neighboursOf("b").next)
    }
}

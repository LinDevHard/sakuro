package com.rinwave.sakuro.core.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryOrganizerTest {

    private val day = 86_400L
    private val now = 1_000L * day + 100 // a little past the start of day 1000

    @Suppress("LongParameterList")
    private fun item(
        id: String,
        title: String = id,
        date: Long = now,
        size: Long = 0,
        duration: Long = 0,
        width: Int = 0,
        height: Int = 0,
        folder: String = "",
    ) = VideoItem(
        id = id,
        title = title,
        uri = "u://$id",
        durationMs = duration,
        width = width,
        height = height,
        sizeBytes = size,
        dateAddedEpochSec = date,
        folderName = folder,
    )

    @Test
    fun sortsByNameAscendingIgnoringCase() {
        val items = listOf(item("1", "banana"), item("2", "Apple"), item("3", "cherry"))
        val sorted = items.sortedBy(SortOrder(LibrarySort.Name, descending = false))
        assertEquals(listOf("Apple", "banana", "cherry"), sorted.map { it.title })
    }

    @Test
    fun numbersInNamesAreSortedByValue() {
        val items = listOf("Show 10", "show 2", "Show 1").map { item(it, folder = it) }
        val byName = SortOrder(LibrarySort.Name, descending = false)
        assertEquals(listOf("Show 1", "show 2", "Show 10"), items.sortedBy(byName).map { it.title })
        assertEquals(
            listOf("Show 10", "show 2", "Show 1"),
            items.sortedBy(byName.copy(descending = true)).map { it.title },
        )
        assertEquals(listOf("Show 1", "show 2", "Show 10"), items.toFolders(SortOrder()).map { it.name })
    }

    @Test
    fun aFolderIsASeriesWhenHalfOfItIs() {
        val episodes = listOf(item("Show - 01.mkv"), item("Show - 02.mkv"))
        assertTrue(episodes.isSeries())
        assertTrue((episodes + item("Menu") + item("Trailer")).isSeries())
        assertFalse((episodes + item("a") + item("b") + item("c")).isSeries())
        assertFalse(listOf(item("Alpha - 01.mkv"), item("Beta - 01.mkv")).isSeries())
        assertFalse(listOf(item("IMG_1234.mp4"), item("IMG_1235.mp4")).isSeries())
        assertFalse(listOf(item("Show - 01.mkv")).isSeries())
    }

    @Test
    fun sortsBySizeDescending() {
        val items = listOf(item("s", size = 10), item("m", size = 30), item("l", size = 20))
        val sorted = items.sortedBy(SortOrder(LibrarySort.Size, descending = true))
        assertEquals(listOf("m", "l", "s"), sorted.map { it.id })
    }

    @Test
    fun sortsByResolutionUsingPixelCount() {
        val hd = item("hd", width = 1280, height = 720)
        val uhd = item("uhd", width = 3840, height = 2160)
        val sd = item("sd", width = 640, height = 480)
        val sorted = listOf(hd, uhd, sd).sortedBy(SortOrder(LibrarySort.Resolution, descending = true))
        assertEquals(listOf("uhd", "hd", "sd"), sorted.map { it.id })
    }

    @Test
    fun groupsIntoFoldersAlphabeticallyWithBlankAsOther() {
        val items = listOf(
            item("a", folder = "Anime"),
            item("b", folder = ""),
            item("c", folder = "Movies"),
            item("d", folder = "Anime"),
        )
        val folders = items.toFolders(SortOrder())
        assertEquals(listOf("Anime", "Movies", "Other"), folders.map { it.name })
        assertEquals(2, folders.first().count)
    }

    @Test
    fun foldersWithTheSameNameStaySeparateAndShowTheirLocation() {
        val phone = item("a", folder = "DCIM").copy(folderId = "1", folderLocation = "Internal storage")
        val card = item("b", folder = "DCIM").copy(folderId = "2", folderLocation = "SD card")
        val movies = item("c", folder = "Movies").copy(folderId = "3", folderLocation = "SD card")
        val folders = listOf(card, phone, movies).toFolders(SortOrder())
        assertEquals(listOf("1", "2", "3"), folders.map { it.key })
        assertEquals(listOf("Internal storage", "SD card", null), folders.map { it.location })
    }

    @Test
    fun videosOutsideAnyFolderShareOther() {
        val folders = listOf(item("a").copy(folderId = "1"), item("b").copy(folderId = "2")).toFolders(SortOrder())
        assertTrue(folders.single().isOther)
        assertEquals(2, folders.single().count)
    }

    @Test
    fun dateSectionsUseRelativeBucketsForDateSort() {
        val items = listOf(
            item("today", date = now),
            item("yesterday", date = now - day),
            item("thisWeek", date = now - 3 * day),
            item("thisMonth", date = now - 15 * day),
            item("earlier", date = now - 90 * day),
        )
        val sections = items.toSections(SortOrder(LibrarySort.DateAdded, descending = true), nowEpochSec = now)
        assertEquals(
            listOf(
                DateBucket.TODAY,
                DateBucket.YESTERDAY,
                DateBucket.THIS_WEEK,
                DateBucket.THIS_MONTH,
                DateBucket.EARLIER,
            ),
            sections.map { it.bucket },
        )
    }

    @Test
    fun nonDateSortProducesSingleUntitledSection() {
        val items = listOf(item("b", "b"), item("a", "a"))
        val sections = items.toSections(SortOrder(LibrarySort.Name, descending = false), nowEpochSec = now)
        assertEquals(1, sections.size)
        assertTrue(sections.single().bucket == null)
        assertEquals(listOf("a", "b"), sections.single().items.map { it.id })
    }

    @Test
    fun emptyInputYieldsNoSectionsOrFolders() {
        assertTrue(emptyList<VideoItem>().toSections(SortOrder(), nowEpochSec = now).isEmpty())
        assertTrue(emptyList<VideoItem>().toFolders(SortOrder()).isEmpty())
    }
}

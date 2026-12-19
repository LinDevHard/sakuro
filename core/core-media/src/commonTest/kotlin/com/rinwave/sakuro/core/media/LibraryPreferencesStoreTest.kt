package com.rinwave.sakuro.core.media

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryPreferencesStoreTest {

    @Test
    fun catalogChangesSurviveRestartAndQuickSwitchPreservesOtherSettings() {
        val settings = MapSettings()
        val store = LibraryPreferencesStore(settings)
        assertEquals(CatalogPreferences(), store.catalog.value)
        val custom = CatalogPreferences(
            view = CatalogView.LargeCards,
            thumbnail = ThumbnailSize.Small,
            start = StartTab.Last,
            showContinue = false,
            showStatus = false,
            showDuration = false,
            showResolution = true,
            showSize = true,
            groupByDate = false,
            hideWatched = true,
        )
        store.updateCatalog { custom }
        val restored = LibraryPreferencesStore(settings)
        assertEquals(custom, restored.catalog.value)
        restored.updateCatalog { it.copy(view = CatalogView.List) }
        assertEquals(custom.copy(view = CatalogView.List), LibraryPreferencesStore(settings).catalog.value)
    }

    @Test
    fun lastTabIsUsedOnlyWhenSelected() {
        val settings = MapSettings()
        val store = LibraryPreferencesStore(settings)
        store.rememberTab(true)
        assertEquals(false, store.startsInFolders())
        store.updateCatalog { it.copy(start = StartTab.Last) }
        assertEquals(true, LibraryPreferencesStore(settings).startsInFolders())
        store.rememberTab(false)
        assertEquals(false, store.startsInFolders())
        store.updateCatalog { it.copy(start = StartTab.Folders) }
        assertEquals(true, store.startsInFolders())
    }

    @Test
    fun filteringRebuildsFolderCoversAndUngroupedOrder() {
        val first = VideoItem("a", "First", "a", 100, folderName = "One", dateAddedEpochSec = 1)
        val second = first.copy(id = "b", uri = "b", dateAddedEpochSec = 2)
        val third = first.copy(id = "c", uri = "c", folderName = "Two")
        val videos = listOf(first, second, third)
        val watched = setOf("b", "c")
        val folder = videos.visibleVideos(true, watched).toFolders(SortOrder()).single()
        assertEquals(first, folder.cover)
        assertEquals(1, folder.count)
        val all = videos.visibleVideos(false, watched)
        assertEquals(videos, all)
        val section = all.toSections(SortOrder(), groupByDate = false).single()
        assertEquals(null, section.bucket)
        assertEquals(second, section.items.first())
    }

    @Test
    fun defaultsToDateAddedDescending() {
        val store = LibraryPreferencesStore(MapSettings())
        assertEquals(SortOrder(LibrarySort.DateAdded, descending = true), store.sortOrder.value)
    }

    @Test
    fun persistsAndReloadsSortOrder() {
        val settings = MapSettings()
        LibraryPreferencesStore(settings).setSortOrder(SortOrder(LibrarySort.Size, descending = false))

        val reloaded = LibraryPreferencesStore(settings)
        assertEquals(SortOrder(LibrarySort.Size, descending = false), reloaded.sortOrder.value)
    }

    @Test
    fun setSortOrderUpdatesFlow() {
        val store = LibraryPreferencesStore(MapSettings())
        store.setSortOrder(SortOrder(LibrarySort.Name, descending = false))
        assertEquals(LibrarySort.Name, store.sortOrder.value.field)
        assertEquals(false, store.sortOrder.value.descending)
    }
}

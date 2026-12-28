package com.rinwave.sakuro.feature.library

import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.LibrarySort
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.VideoSection
import com.rinwave.sakuro.core.media.isSeries
import com.rinwave.sakuro.core.media.toFolders
import com.rinwave.sakuro.core.media.toSections
import com.rinwave.sakuro.core.media.visibleVideos

/** The library sorted and grouped for every place the user can go, so that moving around needs no more work. */
internal data class OrganizedLibrary(
    val sections: List<VideoSection> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    /** Sections of each folder's content by [VideoFolder.key]. */
    val folderSections: Map<String, List<VideoSection>> = emptyMap(),
    /** How each folder is sorted, by [VideoFolder.key]. */
    val folderOrders: Map<String, SortOrder> = emptyMap(),
    /** Every video of each folder by [VideoFolder.key], the watched ones included. */
    val folderVideos: Map<String, List<VideoItem>> = emptyMap(),
    /** There are videos, and the watched ones are left out. */
    val hidesWatched: Boolean = false,
)

/**
 * Takes a while for a large library; keep it off the main thread.
 *
 * A folder has the order the user [chose][chosenOrder] in it. Without one, a series goes from the first
 * episode to the last, whatever the library's [order], and other folders follow the library.
 */
internal fun List<VideoItem>.organize(
    order: SortOrder,
    catalog: CatalogPreferences,
    watched: Set<String>,
    chosenOrder: (folder: String) -> SortOrder?,
): OrganizedLibrary {
    val visible = visibleVideos(catalog.hideWatched, watched)
    val folderVideos = groupBy { it.folderKey }
    val folderOrders = folderVideos.mapValues { (key, videos) ->
        chosenOrder(key) ?: if (videos.isSeries()) EPISODE_ORDER else order
    }
    val folders = visible.toFolders(folderOrders::getValue)
    return OrganizedLibrary(
        sections = visible.toSections(order, groupByDate = catalog.groupByDate),
        folders = folders,
        folderSections = folders.associate {
            it.key to it.items.toSections(folderOrders.getValue(it.key), groupByDate = catalog.groupByDate)
        },
        folderOrders = folderOrders,
        folderVideos = folderVideos,
        hidesWatched = catalog.hideWatched && isNotEmpty(),
    )
}

private val EPISODE_ORDER = SortOrder(LibrarySort.Name, descending = false)

package com.rinwave.sakuro.feature.library

import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.VideoSection
import com.rinwave.sakuro.core.media.toFolders
import com.rinwave.sakuro.core.media.toSections
import com.rinwave.sakuro.core.media.visibleVideos

/** The library sorted and grouped for every place the user can go, so that moving around needs no more work. */
internal data class OrganizedLibrary(
    val sections: List<VideoSection> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    /** Sections of each folder's content by [VideoFolder.key]. */
    val folderSections: Map<String, List<VideoSection>> = emptyMap(),
    /** Every video of each folder by [VideoFolder.key], the watched ones included. */
    val folderVideos: Map<String, List<VideoItem>> = emptyMap(),
    /** There are videos, and the watched ones are left out. */
    val hidesWatched: Boolean = false,
)

/** Takes a while for a large library; keep it off the main thread. */
internal fun List<VideoItem>.organize(
    order: SortOrder,
    catalog: CatalogPreferences,
    watched: Set<String>,
): OrganizedLibrary {
    val visible = visibleVideos(catalog.hideWatched, watched)
    val folders = visible.toFolders(order)
    return OrganizedLibrary(
        sections = visible.toSections(order, groupByDate = catalog.groupByDate),
        folders = folders,
        folderSections = folders.associate { it.key to it.items.toSections(order, groupByDate = catalog.groupByDate) },
        folderVideos = groupBy { it.folderKey },
        hidesWatched = catalog.hideWatched && isNotEmpty(),
    )
}

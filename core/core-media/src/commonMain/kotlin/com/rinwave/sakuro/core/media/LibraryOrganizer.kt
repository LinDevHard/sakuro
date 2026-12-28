package com.rinwave.sakuro.core.media

import kotlinx.serialization.Serializable

/** Library sort field (FEATURES: library sorting). Display labels live in the UI layer. */
enum class LibrarySort {
    DateAdded,
    Name,
    Size,
    Duration,
    Resolution,
    ;

    /** Default direction for this field: descending for everything, ascending for name. */
    val defaultDescending: Boolean get() = this != Name
}

/** Sort order: field + direction. */
@Serializable
data class SortOrder(
    val field: LibrarySort = LibrarySort.DateAdded,
    val descending: Boolean = true,
)

/** Relative age bucket used as a section header for date-sorted lists (resolved to text in the UI). */
enum class DateBucket { TODAY, YESTERDAY, THIS_WEEK, THIS_MONTH, EARLIER }

/** A section of the video list; [bucket] is null for a single, unheadered section. */
data class VideoSection(val bucket: DateBucket?, val items: List<VideoItem>)

/**
 * A folder of videos with a cover and count; [isOther] marks the "no folder" catch-all.
 * [location] is set only when another folder has the same [name].
 */
data class VideoFolder(
    val key: String,
    val name: String,
    val items: List<VideoItem>,
    val location: String? = null,
) {
    val count: Int get() = items.size
    val cover: VideoItem get() = items.first()
    val isOther: Boolean get() = key == FOLDER_OTHER
}

private const val DAY_SECONDS = 86_400L

private fun LibrarySort.valueOf(video: VideoItem): Long = when (this) {
    LibrarySort.DateAdded -> video.dateAddedEpochSec
    LibrarySort.Name -> 0L
    LibrarySort.Size -> video.sizeBytes
    LibrarySort.Duration -> video.durationMs
    LibrarySort.Resolution -> video.width.toLong() * video.height
}

/** Sort by [order]; ties are broken by title so the order stays stable. "Episode 2" goes before "Episode 10". */
fun List<VideoItem>.sortedBy(order: SortOrder): List<VideoItem> {
    val base = compareBy<Pair<VideoItem, NaturalTitle>> { (video) -> order.field.valueOf(video) }
        .thenBy { (_, title) -> title }
    return map { it to NaturalTitle(it.title) }
        .sortedWith(if (order.descending) base.reversed() else base)
        .map { (video) -> video }
}

/** At least half of these videos, and more than one, are episodes of one series. */
fun List<VideoItem>.isSeries(): Boolean {
    val largest = mapNotNull { episodeOf(it.title)?.series }.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
    return largest > 1 && largest * 2 >= size
}

/**
 * Group by folder; named folders come first (alphabetically), the "Other" catch-all last.
 * [orderOf] sorts the videos of the folder with the given [VideoItem.folderKey].
 */
fun List<VideoItem>.toFolders(orderOf: (key: String) -> SortOrder): List<VideoFolder> {
    val folders = groupBy { it.folderKey }.map { (key, items) ->
        VideoFolder(
            key = key,
            name = items.first().folderName.ifBlank { FOLDER_OTHER },
            items = items.sortedBy(orderOf(key)),
            location = items.first().folderLocation.ifBlank { null },
        )
    }
    val sameName = folders.groupingBy { it.name.lowercase() }.eachCount()
    return folders
        .map { if (it.isOther || sameName[it.name.lowercase()] == 1) it.copy(location = null) else it }
        .sortedWith(
            compareBy<VideoFolder> { it.isOther }.thenBy(naturalTitleOrder) { it.name }.thenBy { it.location },
        )
}

/** Every folder in the same [order]. */
fun List<VideoItem>.toFolders(order: SortOrder): List<VideoFolder> = toFolders { order }

/**
 * Group into sections. When sorting by date added, items are bucketed by age
 * (Today / Yesterday / This week / This month / Earlier), Google Photos style;
 * for any other field it returns a single unheadered section.
 */
fun List<VideoItem>.toSections(
    order: SortOrder,
    nowEpochSec: Long = nowEpochSeconds(),
    groupByDate: Boolean = true,
): List<VideoSection> {
    val sorted = sortedBy(order)
    if (!groupByDate || order.field != LibrarySort.DateAdded || sorted.isEmpty()) {
        return if (sorted.isEmpty()) emptyList() else listOf(VideoSection(null, sorted))
    }
    val today = nowEpochSec / DAY_SECONDS
    val grouped = LinkedHashMap<DateBucket, MutableList<VideoItem>>()
    for (item in sorted) {
        val bucket = dateBucketFor(today - item.dateAddedEpochSec / DAY_SECONDS)
        grouped.getOrPut(bucket) { mutableListOf() }.add(item)
    }
    return grouped.map { (bucket, items) -> VideoSection(bucket, items) }
}

private fun dateBucketFor(dayDiff: Long): DateBucket = when {
    dayDiff <= 0 -> DateBucket.TODAY
    dayDiff == 1L -> DateBucket.YESTERDAY
    dayDiff in 2..6 -> DateBucket.THIS_WEEK
    dayDiff in 7..29 -> DateBucket.THIS_MONTH
    else -> DateBucket.EARLIER
}

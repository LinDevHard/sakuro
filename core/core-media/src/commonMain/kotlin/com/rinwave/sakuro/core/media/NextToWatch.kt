package com.rinwave.sakuro.core.media

import com.rinwave.sakuro.core.model.VideoFileName

/** A series and an episode number read from a file name. */
data class Episode(val series: String, val number: Int)

/**
 * Recognizes "Show S01E05", "[Group] Show - 05v2 [1080p]", "[Group] Show [05]", "Show Episode 5",
 * "05 Title" and "Show 05". The season stays out of [Episode.series], so S02E01 continues S01E12.
 * Null for other names: a date or a camera counter must not pass for an episode.
 */
fun episodeOf(title: String): Episode? {
    val name = VideoFileName.title(title)
        .replace(BRACKETED_NUMBER, " - $1 ").replace(TAGS, " ").replace(TECHNICAL, "").trim()
    val match = EPISODE_PATTERNS.firstNotNullOfOrNull { it.find(name) } ?: return null
    val number = match.groupValues[1].toIntOrNull() ?: return null
    val series = name.take(match.range.first).lowercase().replace(SEPARATORS, " ").trim()
    return Episode(series, number)
}

/**
 * What to continue with among the videos of one folder: the video played last if it is unfinished,
 * otherwise the next episode of its series that is not watched yet. Null when nothing was played
 * here or the series is over. [progress] goes from the video played longest ago to the latest.
 */
fun List<VideoItem>.nextToWatch(progress: Map<String, PlaybackProgress>): VideoItem? {
    fun VideoItem.status() = progress[uri]?.status ?: WatchStatus.Unwatched

    val byUri = associateBy { it.uri }
    val last = progress.keys.mapNotNull(byUri::get).lastOrNull { it.status() != WatchStatus.Unwatched }
    if (last == null || last.status() == WatchStatus.InProgress) return last
    val series = episodeOf(last.title)?.series ?: return null
    return filter { queueOrder.compare(it, last) > 0 && it.status() != WatchStatus.Watched }
        .filter { episodeOf(it.title)?.series == series }
        .minWithOrNull(queueOrder)
}

private val BRACKETED_NUMBER = Regex("""\[(\d{1,3})(?:v\d)?]""")
private val TAGS = Regex("""\[[^]]*]|\([^)]*\)""")
private val TECHNICAL =
    Regex("""(?i)[ ._-]+(?:\d{3,4}p|[xh]\.?26[45]|HEVC|WEB-?(DL|Rip)|Blu-?Ray|BD-?Rip)(?![a-z0-9]).*""")
private val SEPARATORS = Regex("""[ ._-]+""")

/** The most telling first; only a marked number may have four digits, unlike years and counters. */
private val EPISODE_PATTERNS = listOf(
    Regex("""(?i)(?<![a-z0-9])S\d{1,2}[ ._-]*E(\d{1,4})(?!\d)"""),
    Regex("""(?i)(?<![\p{L}\d])(?:episode|ep|e|серия|эпизод)[ ._-]*(\d{1,4})(?!\d)"""),
    Regex("""[ _]-[ _](\d{1,4})(?!\d)"""),
    Regex("""^(\d{1,3})(?!\d)"""),
    Regex("""[ ._](\d{1,3})$"""),
)

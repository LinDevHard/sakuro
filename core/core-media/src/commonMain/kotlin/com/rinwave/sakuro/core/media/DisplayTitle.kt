package com.rinwave.sakuro.core.media

private val VIDEO_EXTENSIONS = setOf(
    "3g2", "3gp", "asf", "avi", "divx", "flv", "m2ts", "m4v", "mkv", "mov",
    "mp4", "mpeg", "mpg", "mts", "ogm", "ogv", "ts", "vob", "webm", "wmv",
)

/**
 * The title for lists: the file name without its video extension. Playback keeps using
 * [VideoItem.title], because content detection and subtitle matching read the file name.
 */
val VideoItem.displayTitle: String
    get() {
        val name = title.substringBeforeLast('.')
        val isVideo = title.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
        return if (isVideo && name.isNotBlank()) name else title
    }

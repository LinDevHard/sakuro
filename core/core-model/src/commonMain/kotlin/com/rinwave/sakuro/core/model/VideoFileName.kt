package com.rinwave.sakuro.core.model

private val VIDEO_EXTENSIONS = setOf(
    "3g2", "3gp", "asf", "avi", "divx", "flv", "m2ts", "m4v", "mkv", "mov",
    "mp4", "mpeg", "mpg", "mts", "ogm", "ogv", "ts", "vob", "webm", "wmv",
)

/** Rules for video file names, shared by the local library and network servers. */
object VideoFileName {

    fun isVideo(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

    /** [name] without its video extension. Other dots stay: "Vol. 2" has no extension to drop. */
    fun title(name: String): String {
        val stem = name.substringBeforeLast('.')
        return if (isVideo(name) && stem.isNotBlank()) stem else name
    }
}

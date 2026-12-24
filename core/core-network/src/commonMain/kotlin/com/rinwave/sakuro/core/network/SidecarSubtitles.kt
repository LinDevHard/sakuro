package com.rinwave.sakuro.core.network

/**
 * Subtitle files that belong to [videoName]: the same name with a subtitle extension, optionally
 * followed by tags (`Movie.srt`, `Movie.ru.forced.ass`). Files tagged with [preferredLanguage]
 * come first, then untagged ones.
 */
fun List<NetworkEntry>.sidecarSubtitles(videoName: String, preferredLanguage: String): List<NetworkEntry> {
    val stem = videoName.substringBeforeLast('.').lowercase()
    fun tags(entry: NetworkEntry): List<String> =
        entry.name.substringBeforeLast('.').lowercase().removePrefix(stem)
            .split('.', '_', '-', ' ').filter { it.isNotEmpty() }
    return filter { entry ->
        val name = entry.name.substringBeforeLast('.').lowercase()
        // "Show 1.srt" must not attach to "Show 10.mkv", nor "Show 10.srt" to "Show 1.mkv".
        entry.isSubtitle && (name == stem || name.startsWith("$stem."))
    }.sortedWith(
        compareBy<NetworkEntry> { entry ->
            val tags = tags(entry)
            when {
                preferredLanguage.isNotEmpty() && preferredLanguage.lowercase() in tags -> 0
                tags.isEmpty() -> 1
                else -> 2
            }
        }.thenBy { it.name.lowercase() },
    )
}

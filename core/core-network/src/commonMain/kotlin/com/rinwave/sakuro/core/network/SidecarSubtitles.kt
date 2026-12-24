package com.rinwave.sakuro.core.network

/**
 * Subtitle files that belong to [videoName]: the same name with a subtitle extension, optionally
 * followed by tags (`Movie.srt`, `Movie.ru.forced.ass`). Ordered by [byLanguage].
 */
fun List<NetworkEntry>.sidecarSubtitles(videoName: String, preferredLanguage: String): List<NetworkEntry> {
    val stem = videoName.substringBeforeLast('.').lowercase()
    return filter { entry ->
        val name = entry.name.substringBeforeLast('.').lowercase()
        // "Show 1.srt" must not attach to "Show 10.mkv", nor "Show 10.srt" to "Show 1.mkv".
        entry.isSubtitle && (name == stem || name.startsWith("$stem."))
    }.byLanguage(videoName, preferredLanguage)
}

/** Subtitle files tagged with [preferredLanguage] first, then untagged ones, then the rest. */
fun List<NetworkEntry>.byLanguage(videoName: String, preferredLanguage: String): List<NetworkEntry> {
    val stem = videoName.substringBeforeLast('.').lowercase()
    val language = preferredLanguage.lowercase().substringBefore('-')
    val wanted = languageNames.firstOrNull { language in it } ?: setOf(language)
    return sortedWith(
        compareBy<NetworkEntry> { entry ->
            val tags = entry.name.substringBeforeLast('.').lowercase().removePrefix(stem)
            when {
                language.isNotEmpty() && words(tags).any { it in wanted } -> 0
                tags.isEmpty() -> 1
                else -> 2
            }
        }.thenBy { it.name.lowercase() },
    )
}

/** A folder that holds subtitles rather than episodes: `Subs`, `Rus Subs`, `Субтитры`. */
val NetworkEntry.isSubtitleFolder: Boolean
    get() = isDirectory && (words(name.lowercase()).any { it in folderWords } || "字幕" in name)

private fun words(text: String): List<String> = text.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }

private val folderWords = setOf("sub", "subs", "subtitle", "subtitles", "саб", "сабы", "субтитры")

/** Releases write the language in full (`2_English.srt`) as often as by code. */
private val languageNames = listOf(
    setOf("en", "eng", "english"),
    setOf("ru", "rus", "russian", "русский", "русские"),
    setOf("ja", "jp", "jpn", "japanese"),
    setOf("de", "ger", "deu", "german"),
    setOf("fr", "fre", "fra", "french"),
    setOf("es", "spa", "spanish"),
    setOf("it", "ita", "italian"),
    setOf("pt", "por", "portuguese"),
    setOf("uk", "ukr", "ukrainian"),
    setOf("zh", "chi", "zho", "chinese"),
    setOf("ko", "kor", "korean"),
)

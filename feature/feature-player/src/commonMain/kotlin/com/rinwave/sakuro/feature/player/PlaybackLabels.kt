package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.designsystem.formatTime

private val episodeFile = Regex(
    """(?i)^(?:\[[^]]+]\s*)?(.+?)[ ._-]+(S\d{1,2}E\d{1,3}|- \d{1,3})(?:[ ._-]+.*)?\.(?:mkv|mp4|avi|webm|m4v)$""",
)
private val technicalSuffix = Regex(
    """(?i)[ ._-]+(?:\[|\(|(?:480|720|1080|1440|2160)p\b|x26[45]\b|HEVC\b|WEB-DL\b|BluRay\b).*""",
)

internal fun playbackTitle(original: String): String {
    if ("://" in original) return original
    val match = episodeFile.matchEntire(original) ?: return original
    val series = match.groupValues[1].replace('.', ' ').replace('_', ' ').trim()
    val episode = match.groupValues[2].removePrefix("- ").uppercase()
    val tail = original.substringAfter(match.groupValues[2]).substringBeforeLast('.')
    val name = technicalSuffix.replace(tail, "").replace('.', ' ').replace('_', ' ').trim(' ', '-')
    return listOf(series, episode, name).filter { it.isNotBlank() }.joinToString(" · ")
}

internal fun durationLabel(duration: Long, position: Long, remaining: Boolean): String =
    if (remaining && duration > 0) {
        "−" + formatTime(duration - position.coerceIn(0, duration))
    } else {
        formatTime(duration)
    }

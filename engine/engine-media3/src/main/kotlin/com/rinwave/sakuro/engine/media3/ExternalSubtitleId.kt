package com.rinwave.sakuro.engine.media3

private const val SUBTITLE_PREFIX = "sakuro-sub-"

internal fun externalSubtitleId(index: Int): String = "$SUBTITLE_PREFIX$index"

// MergingMediaPeriod prefixes format IDs with the child index, e.g. "1:sakuro-sub-0".
internal fun externalSubtitleIdOf(formatId: String?): String? =
    formatId?.substringAfterLast(':')?.takeIf { it.startsWith(SUBTITLE_PREFIX) }

package com.rinwave.sakuro.engine.media3

private const val SUBTITLE_PREFIX = "sakuro-sub-"

internal fun externalSubtitleId(index: Int, overlay: Boolean = false): String =
    if (overlay) "${SUBTITLE_PREFIX}overlay-$index" else "$SUBTITLE_PREFIX$index"

// Only extracted sidecar cues use Media3's offset. libass draws on its own clock.
internal fun usesNativeOffset(formatId: String?): Boolean =
    externalSubtitleIdOf(formatId)?.removePrefix(SUBTITLE_PREFIX)?.toIntOrNull() != null

// MergingMediaPeriod prefixes format IDs with the child index, e.g. "1:sakuro-sub-0".
internal fun externalSubtitleIdOf(formatId: String?): String? =
    formatId?.substringAfterLast(':')?.takeIf { it.startsWith(SUBTITLE_PREFIX) }

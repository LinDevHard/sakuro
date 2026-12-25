package com.rinwave.sakuro.engine.media3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.core.player.PlaybackError
import com.rinwave.sakuro.core.player.PlaybackErrorKind
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.player.VideoQuality
import com.rinwave.sakuro.core.player.trackLanguageName
import androidx.media3.extractor.metadata.Chapter as ContainerChapter

private const val DRM_PROTECTED_CODE = "DRM_PROTECTED_CONTENT"
private const val VIDEO_UNSUPPORTED_CODE = "VIDEO_TRACKS_UNSUPPORTED"

@OptIn(UnstableApi::class)
internal fun mapTracks(tracks: Tracks): List<TrackInfo> =
    tracks.groups.flatMapIndexed { groupIndex: Int, group: Tracks.Group ->
        val type = when (group.type) {
            C.TRACK_TYPE_VIDEO -> TrackType.VIDEO
            C.TRACK_TYPE_AUDIO -> TrackType.AUDIO
            C.TRACK_TYPE_TEXT -> TrackType.SUBTITLE
            else -> null
        } ?: return@flatMapIndexed emptyList()
        (0 until group.length).map { trackIndex ->
            val format = group.getTrackFormat(trackIndex)
            TrackInfo(
                id = "$groupIndex:$trackIndex",
                type = type,
                label = format.label ?: format.defaultLabel(type),
                language = format.language,
                selected = group.isTrackSelected(trackIndex),
                external = type == TrackType.SUBTITLE && externalSubtitleIdOf(format.id) != null,
                codec = format.trackCodec(),
                channels = format.channelCount.takeIf { it > 0 },
            )
        }
    }

@OptIn(UnstableApi::class)
private fun Format.trackCodec(): String? {
    val mime = if (sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES) codecs else sampleMimeType
    return mime?.substringAfterLast('/')?.removePrefix("x-")
}

private fun Format.defaultLabel(type: TrackType): String = when (type) {
    TrackType.VIDEO -> if (width > 0 && height > 0) "$width × $height" else ""
    TrackType.AUDIO, TrackType.SUBTITLE -> trackLanguageName(language).orEmpty()
}

/**
 * Media3 1.11 reads MKV and MP4 (Nero/QuickTime) chapters into each track's format metadata.
 * Hidden MKV chapters are internal markers, not navigation.
 */
@OptIn(UnstableApi::class)
internal fun containerChapters(tracks: Tracks): List<Chapter> {
    val chapters = tracks.groups.asSequence()
        .flatMap { group -> (0 until group.length).asSequence().map(group::getTrackFormat) }
        .mapNotNull { it.metadata }
        .flatMap { metadata -> (0 until metadata.length()).asSequence().map(metadata::get) }
        .filterIsInstance<ContainerChapter>()
        .filterNot { it.isHidden }
        .map { Chapter(startMs = it.startTimeMs, title = it.title?.value.orEmpty()) }
        .toList()
    return Chapters.normalize(chapters)
}

/** The variants of the selected adaptive video group, best first. */
@OptIn(UnstableApi::class)
internal fun videoQualities(tracks: Tracks): List<VideoQuality> {
    val groupIndex = tracks.groups.indexOfFirst { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        .takeIf { it >= 0 }
        ?: tracks.groups.indexOfFirst { it.type == C.TRACK_TYPE_VIDEO }
    val group = tracks.groups.getOrNull(groupIndex)
    if (group == null || group.length < 2) return emptyList()
    return (0 until group.length)
        .filter { group.isTrackSupported(it) }
        .map { index -> index to group.getTrackFormat(index) }
        .filter { (_, format) -> format.width > 0 && format.height > 0 }
        .map { (index, format) ->
            VideoQuality(
                id = "$groupIndex:$index",
                width = format.width,
                height = format.height,
                bitrate = format.peakBitrate.takeIf { it > 0 } ?: format.averageBitrate.coerceAtLeast(0),
                frameRate = format.frameRate.takeIf { it > 0 } ?: 0f,
            )
        }
        .sortedWith(compareByDescending<VideoQuality> { it.height * it.width }.thenByDescending { it.bitrate })
}

/** Which of [qualities] is decoding now. */
@OptIn(UnstableApi::class)
internal fun Player.playingQualityId(format: Format?, qualities: List<VideoQuality>): String? {
    if (qualities.isEmpty() || format == null) return null
    val byId = qualities.firstOrNull { quality ->
        val (groupIndex, trackIndex) = parseTrackId(quality.id) ?: return@firstOrNull false
        val group = currentTracks.groups.getOrNull(groupIndex) ?: return@firstOrNull false
        trackIndex < group.length && group.getTrackFormat(trackIndex).id.let { it != null && it == format.id }
    }
    return (byId ?: qualities.firstOrNull { it.width == format.width && it.height == format.height })?.id
}

/** The size of the best playable variant; null when the stream has only one. */
@OptIn(UnstableApi::class)
internal fun bestVariantSize(tracks: Tracks): Pair<Int, Int>? {
    val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        ?: tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
    val best = group?.takeIf { it.length > 1 }?.let { g ->
        (0 until g.length)
            .filter { g.isTrackSupported(it) }
            .map { g.getTrackFormat(it) }
            .filter { it.width > 0 && it.height > 0 }
            .maxByOrNull { it.height }
    }
    return best?.let { it.width to it.height }
}

/**
 * Without a DRM session manager, encrypted tracks are reported as unsupported instead of
 * failing, which would leave a silent black screen. Returns why nothing would play, if so.
 */
@OptIn(UnstableApi::class)
internal fun unplayableReason(tracks: Tracks, remote: Boolean): PlaybackError? {
    val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO || it.type == C.TRACK_TYPE_AUDIO }
    if (groups.isEmpty()) return null
    val video = groups.filter { it.type == C.TRACK_TYPE_VIDEO }
    val encrypted = groups.any { group ->
        !group.isSupported && (0 until group.length).any { group.getTrackFormat(it).drmInitData != null }
    }
    return when {
        encrypted && (video.none { it.isSupported } || groups.none { it.isSupported }) ->
            PlaybackError(PlaybackErrorKind.DRM, DRM_PROTECTED_CODE)
        // Local files keep the old audio-only fallback; a stream that plays nothing is an error.
        remote && video.isNotEmpty() && video.none { it.isSupported } ->
            PlaybackError(PlaybackErrorKind.UNSUPPORTED, VIDEO_UNSUPPORTED_CODE)
        else -> null
    }
}

/** Track ids are "group:track" within the current [Tracks]. */
internal fun parseTrackId(id: String): Pair<Int, Int>? {
    val parts = id.split(":")
    if (parts.size != 2) return null
    val group = parts[0].toIntOrNull() ?: return null
    val track = parts[1].toIntOrNull() ?: return null
    return group to track
}

internal fun TrackSelection.toMedia3TrackType(): Int = when (type) {
    TrackType.VIDEO -> C.TRACK_TYPE_VIDEO
    TrackType.AUDIO -> C.TRACK_TYPE_AUDIO
    TrackType.SUBTITLE -> C.TRACK_TYPE_TEXT
}

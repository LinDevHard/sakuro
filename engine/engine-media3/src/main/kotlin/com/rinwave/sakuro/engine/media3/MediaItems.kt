package com.rinwave.sakuro.engine.media3

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.StreamFormat
import com.rinwave.sakuro.core.model.StreamUrl

@OptIn(UnstableApi::class)
internal fun MediaSource.toMediaItem(subtitles: List<MediaItem.SubtitleConfiguration>): MediaItem =
    MediaItem.Builder()
        .setUri(uri)
        .setMimeType(streamMimeType())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
        .setSubtitleConfigurations(subtitles)
        .build()

internal fun subtitleMimeType(title: String, uri: String): String =
    when ((title.substringAfterLast('.', "").ifBlank { uri.substringAfterLast('.', "") }).lowercase()) {
        "srt" -> MimeTypes.APPLICATION_SUBRIP
        "vtt", "webvtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "xml", "dfxp" -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }

/** Extensionless HLS/DASH links are not recognized by Media3 on their own. */
private fun MediaSource.streamMimeType(): String? {
    if (!StreamUrl.isRemote(uri)) return null
    return when (streamFormat ?: StreamUrl.detectFormat(uri)) {
        StreamFormat.HLS -> MimeTypes.APPLICATION_M3U8
        StreamFormat.DASH -> MimeTypes.APPLICATION_MPD
        StreamFormat.PROGRESSIVE -> null
    }
}

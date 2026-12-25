package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.byLanguage
import com.rinwave.sakuro.core.network.isSubtitleFolder
import com.rinwave.sakuro.core.network.sidecarSubtitles
import com.rinwave.sakuro.core.player.ExternalSubtitle

/** An unreadable folder only costs the extras; the player reports the video's own failure. */
internal suspend fun NetworkRepository.listOrEmpty(serverId: String, path: String): List<NetworkEntry> = try {
    list(serverId, path)
} catch (_: RemoteMediaException) {
    emptyList()
}

/** The videos of a listing as a playback queue. */
internal fun List<NetworkEntry>.videosNextTo(video: NetworkMediaUri): List<VideoItem> {
    fun uriOf(path: String) = NetworkMediaUri(video.serverId, path).toString()
    return filter { it.isVideo }.map { entry ->
        VideoItem(
            id = uriOf(entry.path),
            title = entry.name,
            uri = uriOf(entry.path),
            durationMs = entry.durationMs,
            sizeBytes = entry.sizeBytes,
            folderId = uriOf(video.parentPath),
        )
    }
}

/**
 * The subtitle files of [video]: those beside it in [folder] and those in subtitle folders.
 * Three layouts are common there: `Subs/Movie.srt`, `Subs/<video name>/2_English.srt` and
 * `Subs/<translator>/Movie.ass`. Files without the video's name count only when it is the
 * folder's single video, since otherwise they may belong to another episode.
 */
internal suspend fun NetworkRepository.subtitlesFor(
    video: NetworkMediaUri,
    folder: List<NetworkEntry>,
    preferredLanguage: String,
): List<ExternalSubtitle> {
    val single = folder.count { it.isVideo } == 1
    val stem = video.fileName.substringBeforeLast('.')
    fun List<NetworkEntry>.own() = sidecarSubtitles(video.fileName, preferredLanguage)
    fun List<NetworkEntry>.ownOrLoose() = own().ifEmpty { if (single) filter { it.isSubtitle } else emptyList() }

    val found = folder.own().toMutableList()
    folder.filter { it.isSubtitleFolder }.take(MAX_SUBTITLE_FOLDERS).forEach { subtitles ->
        val inside = listOrEmpty(video.serverId, subtitles.path)
        found += inside.ownOrLoose()
        val folders = inside.filter { it.isDirectory }
        val named = folders.firstOrNull { it.name.equals(stem, ignoreCase = true) }
        if (named != null) {
            found += listOrEmpty(video.serverId, named.path).filter { it.isSubtitle }
        } else {
            folders.take(MAX_SUBTITLE_FOLDERS).forEach { found += listOrEmpty(video.serverId, it.path).ownOrLoose() }
        }
    }
    val base = video.parentPath.trimEnd('/') + "/"
    return found.byLanguage(video.fileName, preferredLanguage).take(MAX_SUBTITLES).map {
        // The path tells apart files of the same name from different translators.
        ExternalSubtitle(NetworkMediaUri(video.serverId, it.path).toString(), title = it.path.removePrefix(base))
    }
}

/** Each one is downloaded before it can be shown. */
private const val MAX_SUBTITLES = 8

/** Every folder is a request to the server. */
private const val MAX_SUBTITLE_FOLDERS = 4

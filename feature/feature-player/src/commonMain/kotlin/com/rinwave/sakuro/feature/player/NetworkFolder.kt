package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteMediaException
import com.rinwave.sakuro.core.network.NetworkRepository
import com.rinwave.sakuro.core.network.sidecarSubtitles
import com.rinwave.sakuro.core.player.ExternalSubtitle

/** What lies next to a video on a server: the episodes around it and its subtitle files. */
internal data class NetworkFolder(
    val videos: List<VideoItem> = emptyList(),
    val subtitles: List<ExternalSubtitle> = emptyList(),
)

/** An unreadable folder only costs these extras; the player reports the video's own failure. */
internal suspend fun NetworkRepository.folderAround(
    video: NetworkMediaUri,
    preferredLanguage: String,
): NetworkFolder {
    val entries = try {
        list(video.serverId, video.parentPath)
    } catch (_: RemoteMediaException) {
        return NetworkFolder()
    }
    fun uriOf(path: String) = NetworkMediaUri(video.serverId, path).toString()
    return NetworkFolder(
        videos = entries.filter { it.isVideo }.map { entry ->
            VideoItem(
                id = uriOf(entry.path),
                title = entry.name,
                uri = uriOf(entry.path),
                durationMs = 0,
                sizeBytes = entry.sizeBytes,
                folderId = uriOf(video.parentPath),
            )
        },
        subtitles = entries.sidecarSubtitles(video.fileName, preferredLanguage)
            .take(MAX_SIDECARS)
            .map { ExternalSubtitle(uri = uriOf(it.path), title = it.name) },
    )
}

/** Each one is downloaded before it can be shown. */
private const val MAX_SIDECARS = 8

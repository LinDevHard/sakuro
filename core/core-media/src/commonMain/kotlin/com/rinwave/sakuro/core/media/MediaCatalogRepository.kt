package com.rinwave.sakuro.core.media

import kotlin.concurrent.Volatile

/**
 * The local library as the whole app sees it. Keeps the result of the last scan, so that
 * a screen that needs one folder does not read the whole library again.
 */
class MediaCatalogRepository(private val library: MediaLibrary) {

    private class Snapshot(val videos: List<VideoItem>, val revision: Int)

    @Volatile
    private var snapshot: Snapshot? = null

    /** Reads the whole library and keeps the result. Null when it could not be read; the last result stays. */
    suspend fun refresh(): List<VideoItem>? {
        // Taken before the scan: a change during it may be missing from the result.
        val revision = LibraryEvents.revision
        val videos = library.scan() ?: return null
        snapshot = Snapshot(videos, revision)
        return videos
    }

    /**
     * The videos in the folder of the video at [uri], including that video. Empty when the
     * library does not hold it, as with a web link. Reads at most that one folder.
     */
    suspend fun folderOf(uri: String): List<VideoItem> {
        val known = snapshot?.takeIf { it.revision == LibraryEvents.revision }?.videos?.folderOf(uri).orEmpty()
        return known.ifEmpty { library.folderOf(uri) }
    }

    /** See [MediaLibrary.requestSystemRescan]. */
    fun requestSystemRescan() = library.requestSystemRescan()
}

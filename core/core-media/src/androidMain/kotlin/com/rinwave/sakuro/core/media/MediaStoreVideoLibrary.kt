package com.rinwave.sakuro.core.media

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Library backed by MediaStore. */
class MediaStoreVideoLibrary(private val context: Context) : MediaLibrary {

    /** MediaStore change observer: refreshes the list when videos are added or removed. */
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = LibraryEvents.requestRefresh()
    }

    init {
        // notifyForDescendants=true so nested URIs are caught too.
        context.contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
    }

    /**
     * Ask MediaScanner to re-index storage. `scanFile` picks up new files;
     * the update itself arrives asynchronously through the [observer].
     */
    override fun requestSystemRescan() {
        val roots = listOfNotNull(
            Environment.getExternalStorageDirectory(),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        ).plus(storageRoots()).filter { it.exists() }.map { it.absolutePath }.distinct().toTypedArray()
        if (roots.isNotEmpty()) {
            runCatching { MediaScannerConnection.scanFile(context, roots, null, null) }
        }
    }

    /** Roots of the internal storage and of every mounted card or drive that apps can see. */
    private fun storageRoots(): List<File> = context.getExternalFilesDirs(null)
        .filterNotNull()
        .map { File(it.absolutePath.substringBefore("/Android/")) }

    /** Names the place that holds the folder of [videoPath], such as "SD card/Shows". */
    private fun folderLocation(videoPath: String, roots: List<File>): String {
        val container = File(videoPath).parentFile?.parentFile ?: return ""
        val root = roots.firstOrNull { container.startsWith(it) } ?: return container.path
        val volume = context.getSystemService(StorageManager::class.java)
            ?.getStorageVolume(root)?.getDescription(context) ?: root.name
        val inside = container.relativeTo(root).path
        return if (inside.isEmpty()) volume else "$volume/$inside"
    }

    override suspend fun scan(): List<VideoItem>? = withContext(Dispatchers.IO) { query() }

    override suspend fun folderOf(uri: String): List<VideoItem> {
        // Links, picked documents and other providers' files are not in this collection.
        val id = uri.removePrefix("${MediaStore.Video.Media.EXTERNAL_CONTENT_URI}/").toLongOrNull()
            ?: return emptyList()
        return withContext(Dispatchers.IO) {
            bucketOf(id)?.let { query("${MediaStore.Video.Media.BUCKET_ID} = ?", arrayOf(it)) }.orEmpty()
        }
    }

    private fun bucketOf(id: Long): String? = runCatching {
        context.contentResolver.query(
            ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
            arrayOf(MediaStore.Video.Media.BUCKET_ID),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    /** Null when the reading fails, even halfway: a part of the videos must not pass for all of them. */
    private fun query(selection: String? = null, selectionArgs: Array<String>? = null): List<VideoItem>? {
        val roots = storageRoots()
        val locations = mutableMapOf<String, String>()
        return runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                PROJECTION,
                selection,
                selectionArgs,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)

                @Suppress("DEPRECATION")
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val items = mutableListOf<VideoItem>()
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val folderId = cursor.getString(bucketIdCol).orEmpty()
                    items += VideoItem(
                        id = id.toString(),
                        title = cursor.getString(nameCol) ?: "Untitled",
                        uri = contentUri.toString(),
                        durationMs = cursor.getLong(durationCol),
                        width = cursor.getInt(widthCol),
                        height = cursor.getInt(heightCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        dateAddedEpochSec = cursor.getLong(dateCol),
                        folderName = cursor.getString(bucketCol).orEmpty(),
                        folderId = folderId,
                        folderLocation = locations.getOrPut(folderId) {
                            cursor.getString(pathCol)?.let { folderLocation(it, roots) }.orEmpty()
                        },
                    )
                }
                items
            }
        }.onFailure { Log.w(TAG, "MediaStore could not be read", it) }.getOrNull()
    }

    private companion object {
        const val TAG = "SakuroLibrary"

        val PROJECTION = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.BUCKET_ID,
            @Suppress("DEPRECATION") // Only shown to the user, never opened.
            MediaStore.Video.Media.DATA,
        )
    }
}

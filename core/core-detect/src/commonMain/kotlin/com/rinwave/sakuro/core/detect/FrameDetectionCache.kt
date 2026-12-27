package com.rinwave.sakuro.core.detect

import com.rinwave.sakuro.core.model.ContentClass
import com.russhwolf.settings.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Frame analysis results that survive a restart, one per file. An entry is valid only for the
 * stamp it was stored with, so a replaced file is analyzed again. "Undecided" is stored too:
 * the same frames would not decide it next time either.
 *
 * Files are keyed by a hash of the uri: the cache does not keep a list of what was watched.
 * On overflow of [MAX_ENTRIES] the oldest result is evicted.
 */
class FrameDetectionCache(private val settings: Settings = Settings()) {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), Entry.serializer())
    private val mutex = Mutex()
    private val entries by lazy { load() }

    suspend fun get(uri: String, stamp: String): ContentDetection? = mutex.withLock {
        entries[key(uri)]?.takeIf { it.stamp == stamp }
            ?.let { ContentDetection(it.contentClass, it.confidence, it.source) }
    }

    suspend fun put(uri: String, stamp: String, detection: ContentDetection) = mutex.withLock {
        entries.remove(key(uri))
        entries[key(uri)] = Entry(stamp, detection.contentClass, detection.confidence, detection.source)
        while (entries.size > MAX_ENTRIES) entries.remove(entries.keys.first())
        settings.putString(KEY_DETECTIONS, json.encodeToString(serializer, entries))
    }

    private fun key(uri: String): String = uri.hashCode().toString()

    private fun load(): LinkedHashMap<String, Entry> {
        val stored = settings.getStringOrNull(KEY_DETECTIONS)
            ?.let { raw -> runCatching { json.decodeFromString(serializer, raw) }.getOrNull() }
        return LinkedHashMap(stored.orEmpty())
    }

    @Serializable
    private data class Entry(
        val stamp: String,
        val contentClass: ContentClass,
        val confidence: Float,
        val source: String,
    )

    companion object {
        const val MAX_ENTRIES = 500

        private const val KEY_DETECTIONS = "frame_detections"
    }
}

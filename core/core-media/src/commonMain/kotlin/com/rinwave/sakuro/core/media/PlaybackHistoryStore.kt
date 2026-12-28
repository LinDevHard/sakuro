package com.rinwave.sakuro.core.media

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class WatchStatus { Unwatched, InProgress, Watched }

data class PlaybackProgress(val positionMs: Long, val durationMs: Long) {
    val fraction: Float
        get() = if (durationMs > 0) {
            (positionMs.toDouble() / durationMs).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

    val status: WatchStatus
        get() = when {
            durationMs <= 0 -> WatchStatus.Unwatched
            fraction >= RESUME_COMPLETE_FRACTION -> WatchStatus.Watched
            positionMs <= RESUME_EDGE_MS -> WatchStatus.Unwatched
            positionMs >= durationMs - RESUME_EDGE_MS -> WatchStatus.Watched
            else -> WatchStatus.InProgress
        }

    val resumePositionMs: Long
        get() = if (status == WatchStatus.InProgress) positionMs else 0L

    private companion object {
        const val RESUME_EDGE_MS = 5_000L
        const val RESUME_COMPLETE_FRACTION = 0.95f
    }
}

/**
 * Bounded local history. Call mutations serially; callers throttle periodic playback updates.
 *
 * While one video plays, only its position is written, to [checkpoint]; the whole history is
 * written when another video takes the first place or something is cleared. Android rewrites the
 * whole preferences file on any change, so the app keeps [checkpoint] in a file of its own.
 */
class PlaybackHistoryStore(
    private val settings: Settings = Settings(),
    private val checkpoint: Settings = settings,
) {
    // StateFlow conflates equal maps even when their retention order changes.
    private var persistedEntries = load()
    val entries: StateFlow<Map<String, PlaybackProgress>>
        field = MutableStateFlow(persistedEntries)
    val recentUnfinishedUris: StateFlow<List<String>>
        field = MutableStateFlow(persistedEntries.recentUnfinished())

    private fun Map<String, PlaybackProgress>.recentUnfinished(): List<String> =
        filterValues { it.status == WatchStatus.InProgress }.keys.toList().asReversed()

    /** Null until the user decides: then only a series goes on by itself. */
    val autoPlayNext: StateFlow<Boolean?>
        field = MutableStateFlow<Boolean?>(
            runCatching { settings.getBooleanOrNull(KEY_AUTO_PLAY_NEXT) }.getOrNull(),
        )

    fun entry(uri: String): PlaybackProgress? = entries.value[uri]

    fun record(uri: String, positionMs: Long, durationMs: Long) {
        if (uri.isBlank() || positionMs < 0 || durationMs <= 0) return
        val progress = PlaybackProgress(positionMs.coerceAtMost(durationMs), durationMs)
        if (uri == persistedEntries.keys.lastOrNull()) {
            // Still the latest video: the order stays and the other entries are already stored.
            checkpoint.putString(KEY_CHECKPOINT, encodeEntry(uri, progress))
            publish(persistedEntries + (uri to progress))
            return
        }
        val updated = persistedEntries.toMutableMap()
        updated.remove(uri)
        updated[uri] = progress
        while (updated.size > MAX_ENTRIES) updated.remove(updated.keys.first())
        save(updated)
    }

    fun clear(uri: String) = save(persistedEntries - uri)

    fun clearAll() = save(emptyMap())

    fun setAutoPlayNext(enabled: Boolean) {
        settings.putBoolean(KEY_AUTO_PLAY_NEXT, enabled)
        autoPlayNext.value = enabled
    }

    private fun save(values: Map<String, PlaybackProgress>) {
        settings.putString(
            KEY_HISTORY,
            values.entries.joinToString("\n") { (uri, progress) -> encodeEntry(uri, progress) },
        )
        // Second, so that dying in between never loses a position (see [load]).
        checkpoint.remove(KEY_CHECKPOINT)
        publish(values)
    }

    private fun publish(values: Map<String, PlaybackProgress>) {
        persistedEntries = values
        entries.value = values
        recentUnfinishedUris.value = values.recentUnfinished()
    }

    private fun load(): Map<String, PlaybackProgress> {
        val raw = runCatching { settings.getString(KEY_HISTORY, "") }.getOrDefault("")
        val restored = linkedMapOf<String, PlaybackProgress>()
        raw.lineSequence().forEach { line ->
            decodeEntry(line)?.let { (uri, progress) ->
                restored.remove(uri)
                restored[uri] = progress
                if (restored.size > MAX_ENTRIES) restored.remove(restored.keys.first())
            }
        }
        // A checkpoint only ever belongs to the latest video; any other is a leftover.
        val saved = runCatching { checkpoint.getString(KEY_CHECKPOINT, "") }.getOrDefault("")
        decodeEntry(saved)?.let { (uri, progress) ->
            if (uri == restored.keys.lastOrNull()) restored[uri] = progress
        }
        return restored
    }

    private companion object {
        const val KEY_HISTORY = "playback_history_v1"
        const val KEY_CHECKPOINT = "playback_checkpoint_v1"
        const val KEY_AUTO_PLAY_NEXT = "playback_auto_play_next"
        const val MAX_ENTRIES = 200

        fun encodeEntry(uri: String, progress: PlaybackProgress): String =
            "${encodeUri(uri)}\t${progress.positionMs}\t${progress.durationMs}"

        // Fixed-width UTF-16 hex keeps arbitrary URIs separate from record delimiters.
        fun encodeUri(uri: String): String =
            uri.map { it.code.toString(16).padStart(4, '0') }.joinToString("")

        fun decodeEntry(line: String): Pair<String, PlaybackProgress>? {
            val fields = line.split('\t')
            if (!hasValidEncodedUri(fields)) return null
            val uri = buildString {
                for (chunk in fields[0].chunked(4)) {
                    append((chunk.toIntOrNull(16) ?: return null).toChar())
                }
            }
            val position = fields[1].toLongOrNull() ?: return null
            val duration = fields[2].toLongOrNull() ?: return null
            if (!hasValidProgress(uri, position, duration)) return null
            return uri to PlaybackProgress(position, duration)
        }

        private fun hasValidEncodedUri(fields: List<String>): Boolean =
            fields.size == 3 && fields[0].isNotEmpty() && fields[0].length % 4 == 0

        private fun hasValidProgress(uri: String, position: Long, duration: Long): Boolean =
            uri.isNotBlank() && position >= 0 && duration > 0 && position <= duration
    }
}

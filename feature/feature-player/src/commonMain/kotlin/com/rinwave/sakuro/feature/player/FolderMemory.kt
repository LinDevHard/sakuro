package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.FolderChoices
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.TrackChoice
import com.rinwave.sakuro.core.player.TrackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The choices made earlier in this video's folder. The folder of a local video may become known
 * only after playback starts; what the user chooses before that is kept and stored then.
 */
internal class FolderMemory(private val store: FolderChoicesStore) {
    private var folder: String? = null
    private val early = mutableListOf<(FolderChoices) -> FolderChoices>()

    /** What was remembered when the video was opened; null until the folder is known. */
    val remembered: StateFlow<FolderChoices?>
        field = MutableStateFlow<FolderChoices?>(null)

    fun onFolderKnown(key: String) {
        if (folder != null || key.isBlank()) return
        folder = key
        remembered.value = store.choicesFor(key)
        early.forEach { store.update(key, it) }
        early.clear()
    }

    fun update(change: (FolderChoices) -> FolderChoices) {
        val key = folder
        if (key == null) early += change else store.update(key, change)
    }
}

/** Describes this track so that [findIn] can recognize its counterpart in another file. */
internal fun TrackInfo.toChoice(all: List<TrackInfo>): TrackChoice = TrackChoice(
    language = knownLanguage(),
    label = label,
    ordinal = all.filter { it.type == type && it.knownLanguage() == knownLanguage() }
        .indexOfFirst { it.id == id }.coerceAtLeast(0),
    external = external,
)

/**
 * The track of another episode that this choice means, or null to leave the engine's own pick.
 * [tracks] are of one type. The label tells apart tracks of one language, such as signs and full
 * subtitles; names of subtitle files differ in the episode number only.
 */
internal fun TrackChoice.findIn(tracks: List<TrackInfo>): TrackInfo? {
    val wanted = language
    val candidates = if (wanted == null) {
        tracks.filter { it.knownLanguage() == null && it.external == external }
    } else {
        tracks.filter { it.knownLanguage() == wanted }
            .ifEmpty { tracks.filter { it.knownLanguage()?.substringBefore('-') == wanted.substringBefore('-') } }
    }
    return candidates.firstOrNull { it.label == label }
        ?: candidates.firstOrNull { it.label.withoutNumbers() == label.withoutNumbers() }
        ?: candidates.getOrNull(ordinal)
        ?: candidates.firstOrNull().takeIf { wanted != null }
}

private fun TrackInfo.knownLanguage(): String? =
    language?.lowercase()?.replace('_', '-')?.takeUnless { it.isBlank() || it == "und" }

private fun String.withoutNumbers(): String = replace(DIGITS, "#").lowercase()

private val DIGITS = Regex("""\d+""")

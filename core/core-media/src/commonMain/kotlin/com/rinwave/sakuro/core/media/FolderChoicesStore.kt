package com.rinwave.sakuro.core.media

import com.russhwolf.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile

/** What to look for among another episode's tracks: their ids differ from file to file. */
@Serializable
data class TrackChoice(
    val language: String? = null,
    val label: String = "",
    /** The place among the tracks of the same language, for when no label matches. */
    val ordinal: Int = 0,
    val external: Boolean = false,
)

/** The last choices made in one folder; null where the user has not chosen. */
@Serializable
data class FolderChoices(
    val audio: TrackChoice? = null,
    val subtitle: TrackChoice? = null,
    /** The user turned subtitles off; [subtitle] is null then. */
    val subtitlesOff: Boolean = false,
    /** May name a preset deleted since; the reader checks it. */
    val presetId: String? = null,
    /** How the library sorts this folder. */
    val sort: SortOrder? = null,
)

/**
 * Remembers the choices for a folder of episodes, so that the next one starts the same way.
 * Folders are named by [VideoItem.folderId], or by name without one. Beyond [MAX_FOLDERS] the
 * folder changed longest ago is forgotten.
 */
class FolderChoicesStore(private val settings: Settings = Settings()) {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), FolderChoices.serializer())

    /** The library reads it while sorting in the background. */
    @Volatile
    private var folders: Map<String, FolderChoices> = load()

    fun choicesFor(folder: String): FolderChoices = folders[folder] ?: FolderChoices()

    fun update(folder: String, change: (FolderChoices) -> FolderChoices) {
        val current = choicesFor(folder)
        val changed = change(current)
        if (folder.isBlank() || changed == current) return
        val updated = LinkedHashMap(folders)
        updated.remove(folder)
        updated[folder] = changed
        while (updated.size > MAX_FOLDERS) updated.remove(updated.keys.first())
        settings.putString(KEY_FOLDERS, json.encodeToString(serializer, updated))
        folders = updated
    }

    private fun load(): Map<String, FolderChoices> {
        val raw = settings.getStringOrNull(KEY_FOLDERS) ?: return emptyMap()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyMap())
    }

    companion object {
        const val MAX_FOLDERS = 200

        private const val KEY_FOLDERS = "folder_choices"
    }
}

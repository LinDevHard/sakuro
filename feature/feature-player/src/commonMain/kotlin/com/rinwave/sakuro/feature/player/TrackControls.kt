package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.FolderChoices
import com.rinwave.sakuro.core.media.TrackChoice
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.settings.SakuroSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal enum class SubtitleToggleResult {
    ENABLED,
    DISABLED,
    UNAVAILABLE,
}

/** Audio and subtitle choices; those that outlive the video go to [settings]. */
internal class TrackControls(
    private val engine: PlayerEngine,
    private val settings: SakuroSettings,
    private val scope: CoroutineScope,
    private val folder: FolderMemory,
) {
    private var muted = false
    private var lastSubtitleTrackId: String? = null

    /** Types the user has decided on in this video; the folder's choice no longer applies to them. */
    private val decided = mutableSetOf<TrackType>()

    init {
        engine.setSubtitlePreferences(settings.subtitlePreferences.value)
    }

    fun start() {
        scope.launch { settings.subtitlePreferences.collect { engine.setSubtitlePreferences(it) } }
        scope.launch { settings.audioDelayMs.collect { engine.setAudioDelay(it) } }
        // Every change of the list counts: a server's subtitle files arrive later and get selected.
        scope.launch {
            combine(
                engine.state.map { it.tracks }.distinctUntilChanged(),
                folder.remembered.filterNotNull(),
                ::Pair,
            ).collect { (tracks, choices) -> applyRemembered(tracks, choices) }
        }
    }

    private fun applyRemembered(tracks: List<TrackInfo>, choices: FolderChoices) {
        if (TrackType.AUDIO !in decided) applyRemembered(choices.audio, tracks.filter { it.type == TrackType.AUDIO })
        if (TrackType.SUBTITLE in decided) return
        val subtitles = tracks.filter { it.type == TrackType.SUBTITLE }
        if (!choices.subtitlesOff) {
            applyRemembered(choices.subtitle, subtitles)
        } else if (subtitles.any { it.selected }) {
            engine.selectTrack(TrackSelection(null, TrackType.SUBTITLE))
        }
    }

    private fun applyRemembered(choice: TrackChoice?, tracks: List<TrackInfo>) {
        val track = choice?.findIn(tracks) ?: return
        if (!track.selected) engine.selectTrack(TrackSelection(track.id, track.type))
    }

    /** The user's own decision: it holds for this video and is remembered for the folder. */
    private fun choose(selection: TrackSelection) {
        decided += selection.type
        val tracks = engine.state.value.tracks
        val choice = tracks.firstOrNull { it.type == selection.type && it.id == selection.trackId }?.toChoice(tracks)
        when (selection.type) {
            TrackType.AUDIO -> if (choice != null) folder.update { it.copy(audio = choice) }
            TrackType.SUBTITLE -> if (choice != null || selection.trackId == null) {
                folder.update { it.copy(subtitle = choice, subtitlesOff = choice == null) }
            }
            TrackType.VIDEO -> Unit
        }
        engine.selectTrack(selection)
    }

    fun toggleMute(): Boolean {
        muted = !muted
        engine.setMuted(muted)
        return muted
    }

    fun toggleSubtitles(): SubtitleToggleResult {
        val tracks = engine.state.value.tracks.filter { it.type == TrackType.SUBTITLE }
        val selected = tracks.firstOrNull { it.selected }
        if (selected != null) {
            lastSubtitleTrackId = selected.id
            choose(TrackSelection(null, TrackType.SUBTITLE))
            return SubtitleToggleResult.DISABLED
        }
        val track = subtitleToEnable(tracks, lastSubtitleTrackId, settings.subtitlePreferences.value.preferredLanguage)
            ?: return SubtitleToggleResult.UNAVAILABLE
        choose(TrackSelection(track.id, TrackType.SUBTITLE))
        return SubtitleToggleResult.ENABLED
    }

    fun selectTrack(selection: TrackSelection) {
        if (selection.type == TrackType.SUBTITLE) {
            val tracks = engine.state.value.tracks.filter { it.type == TrackType.SUBTITLE }
            val track = tracks.firstOrNull { it.id == selection.trackId }
            lastSubtitleTrackId = track?.id ?: tracks.firstOrNull { it.selected }?.id ?: lastSubtitleTrackId
            val language = track?.language
            if (!language.isNullOrBlank()) {
                val preferences = settings.subtitlePreferences.value.copy(preferredLanguage = language)
                engine.setSubtitlePreferences(preferences)
                settings.setSubtitlePreferences(preferences)
            }
        }
        choose(selection)
    }

    fun setSubtitleAppearance(value: SubtitlePreferences) = settings.setSubtitlePreferences(value)

    fun setSubtitleDelay(delayMs: Int) {
        settings.setSubtitlePreferences(settings.subtitlePreferences.value.copy(delayMs = delayMs.toLong()))
    }

    /** Global: the offset belongs to the headphones, not to one video. */
    fun setAudioDelay(delayMs: Int) = settings.setAudioDelayMs(delayMs)

    /** The engine shows the added file; the folder's choice must not switch away from it. */
    fun addSubtitle(uri: String, title: String) {
        decided += TrackType.SUBTITLE
        engine.addExternalSubtitle(ExternalSubtitle(uri = uri, title = title))
    }

    /** Adds a subtitle file; returns whether the engine has switched to it. */
    suspend fun attachSubtitle(uri: String, title: String): Boolean {
        val previous = engine.state.value.tracks.filter { it.external && it.selected }
        addSubtitle(uri, title)
        return withTimeoutOrNull(ATTACH_TIMEOUT_MS) {
            engine.state.first { player -> player.tracks.any { it.external && it.selected && it !in previous } }
        } != null
    }

    private companion object {
        const val ATTACH_TIMEOUT_MS = 5_000L
    }
}

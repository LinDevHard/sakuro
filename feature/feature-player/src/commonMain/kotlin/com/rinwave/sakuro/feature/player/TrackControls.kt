package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.settings.SakuroSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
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
) {
    private var muted = false
    private var lastSubtitleTrackId: String? = null

    init {
        engine.setSubtitlePreferences(settings.subtitlePreferences.value)
    }

    fun start() {
        scope.launch { settings.subtitlePreferences.collect { engine.setSubtitlePreferences(it) } }
        scope.launch { settings.audioDelayMs.collect { engine.setAudioDelay(it) } }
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
            engine.selectTrack(TrackSelection(null, TrackType.SUBTITLE))
            return SubtitleToggleResult.DISABLED
        }
        val track = subtitleToEnable(tracks, lastSubtitleTrackId, settings.subtitlePreferences.value.preferredLanguage)
            ?: return SubtitleToggleResult.UNAVAILABLE
        engine.selectTrack(TrackSelection(track.id, TrackType.SUBTITLE))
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
        engine.selectTrack(selection)
    }

    fun setSubtitleAppearance(value: SubtitlePreferences) = settings.setSubtitlePreferences(value)

    fun setSubtitleDelay(delayMs: Int) {
        settings.setSubtitlePreferences(settings.subtitlePreferences.value.copy(delayMs = delayMs.toLong()))
    }

    /** Global: the offset belongs to the headphones, not to one video. */
    fun setAudioDelay(delayMs: Int) = settings.setAudioDelayMs(delayMs)

    fun addSubtitle(uri: String, title: String) =
        engine.addExternalSubtitle(ExternalSubtitle(uri = uri, title = title))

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

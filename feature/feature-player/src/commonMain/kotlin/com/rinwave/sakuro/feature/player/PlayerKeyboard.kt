package com.rinwave.sakuro.feature.player

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** Turns keys of a keyboard or a TV remote into player commands. */
internal class PlayerKeyboard(
    private val component: PlayerComponent,
    private val ui: PlayerScreenState,
    private val fullscreen: FullscreenControl,
    private val enabled: Boolean,
) {
    private val seekStepSec: Int get() = component.settings.seekStepSec.value

    /** True when the key is taken: it is pressed and released here, and the command runs on release. */
    fun onKey(event: KeyEvent): Boolean {
        val hasModifier =
            event.isAltPressed || event.isCtrlPressed || event.isMetaPressed || event.isShiftPressed
        if (!enabled || hasModifier) return false

        val fromDpad = event.isDpadInput()
        if (fromDpad && ui.videoFocused && event.key.isDirectionKey()) {
            if (event.type == KeyEventType.KeyDown) {
                ui.requestTransportFocus = true
                ui.controlsVisible = true
            }
            return true
        }
        val key = if (fromDpad) event.key else event.shortcutKey()
        val shortcut = shortcutFor(key, ui.videoFocused, seekStepSec, fromDpad, fullscreen.mode)
            ?: return false
        if (event.type == KeyEventType.KeyUp) {
            ui.showFeedback(run(shortcut))
        }
        return true
    }

    /** Returns what to tell the user, null when the change speaks for itself. */
    private fun run(shortcut: PlayerShortcut): ShortcutFeedback? = when (shortcut.command) {
        ShortcutCommand.HELP -> {
            ui.shortcutsVisible = true
            null
        }
        ShortcutCommand.MUTE -> if (component.tracks.toggleMute()) {
            ShortcutFeedback.MUTED
        } else {
            ShortcutFeedback.UNMUTED
        }
        ShortcutCommand.SUBTITLES -> when (component.tracks.toggleSubtitles()) {
            SubtitleToggleResult.ENABLED -> ShortcutFeedback.SUBTITLES_ON
            SubtitleToggleResult.DISABLED -> ShortcutFeedback.SUBTITLES_OFF
            SubtitleToggleResult.UNAVAILABLE -> ShortcutFeedback.SUBTITLES_UNAVAILABLE
        }
        ShortcutCommand.FULLSCREEN, ShortcutCommand.EXIT_FULLSCREEN ->
            fullscreen.set(enabled = shortcut.command == ShortcutCommand.FULLSCREEN && !fullscreen.isOn)
        ShortcutCommand.PLAY_PAUSE -> if (component.engine.state.value.isPlaying) {
            component.engine.pause()
            ShortcutFeedback.PAUSED
        } else {
            component.engine.play()
            ShortcutFeedback.PLAYING
        }
        ShortcutCommand.SEEK -> if (ui.seekWithIndicator(shortcut.seekSeconds, verticalFraction = 0.5f)) {
            null
        } else {
            ui.doubleTapSeek = null
            component.engine.state.value.failedSeekFeedback(shortcut.seekSeconds)
        }
    }
}

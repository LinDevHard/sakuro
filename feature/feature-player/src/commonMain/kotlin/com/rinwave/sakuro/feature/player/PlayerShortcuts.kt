package com.rinwave.sakuro.feature.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_keyboard_shortcuts
import com.rinwave.sakuro.feature.player.resources.player_keyboard_shortcuts_fullscreen
import com.rinwave.sakuro.feature.player.resources.player_shortcut_exit_fullscreen
import com.rinwave.sakuro.feature.player.resources.player_shortcut_mute
import com.rinwave.sakuro.feature.player.resources.player_shortcut_play_pause
import com.rinwave.sakuro.feature.player.resources.player_shortcut_seek
import com.rinwave.sakuro.feature.player.resources.player_shortcut_show_system_bars
import com.rinwave.sakuro.feature.player.resources.player_shortcut_space
import com.rinwave.sakuro.feature.player.resources.player_shortcut_subtitles
import com.rinwave.sakuro.feature.player.resources.player_shortcut_toggle_system_bars
import org.jetbrains.compose.resources.StringResource

private const val KEYBOARD_SEEK_SECONDS = 15

internal enum class ShortcutCommand {
    SEEK,
    PLAY_PAUSE,
    MUTE,
    SUBTITLES,
    FULLSCREEN,
    EXIT_FULLSCREEN,
    HELP,
}

internal enum class FullscreenMode {
    UNAVAILABLE,
    WINDOWED,
    FULLSCREEN,
}

internal data class PlayerShortcut(val command: ShortcutCommand, val seekSeconds: Int = 0)

internal enum class ShortcutAvailability(val requiresVideoFocus: Boolean = false) {
    PLAYER,
    VIDEO(requiresVideoFocus = true),
    VIDEO_KEYBOARD(requiresVideoFocus = true),
    FULLSCREEN_SUPPORTED,
    FULLSCREEN_ACTIVE;

    fun allows(videoFocused: Boolean, fromDpad: Boolean, fullscreenMode: FullscreenMode): Boolean {
        if (requiresVideoFocus && !videoFocused) return false
        return when (this) {
            VIDEO_KEYBOARD -> !fromDpad
            FULLSCREEN_SUPPORTED -> fullscreenMode != FullscreenMode.UNAVAILABLE
            FULLSCREEN_ACTIVE -> fullscreenMode == FullscreenMode.FULLSCREEN
            else -> true
        }
    }
}

internal data class ShortcutKey(
    val key: Key,
    val label: String,
    val labelResource: StringResource? = null,
    val seekDirection: Int = 0,
    val physicalLetter: Boolean = false,
    val cyrillicAlias: Char? = null,
)

internal data class ShortcutDefinition(
    val keys: List<ShortcutKey>,
    val command: ShortcutCommand,
    val description: StringResource,
    val availability: ShortcutAvailability = ShortcutAvailability.PLAYER,
    val fixedSeekSeconds: Int? = null,
    val immersiveDescription: StringResource = description,
) {
    fun seekSeconds(step: Int): Int = fixedSeekSeconds ?: step
}

private fun letterKey(key: Key, label: String, cyrillicAlias: Char? = null, seekDirection: Int = 0) =
    ShortcutKey(key, label, seekDirection = seekDirection, physicalLetter = true, cyrillicAlias = cyrillicAlias)

private val shortcutDefinitions = listOf(
    ShortcutDefinition(
        listOf(
            letterKey(Key.J, "J", 'о', seekDirection = -1),
            letterKey(Key.L, "L", 'д', seekDirection = 1),
        ),
        ShortcutCommand.SEEK,
        Res.string.player_shortcut_seek,
        fixedSeekSeconds = KEYBOARD_SEEK_SECONDS,
    ),
    ShortcutDefinition(
        listOf(
            ShortcutKey(Key.DirectionLeft, "←", seekDirection = -1),
            ShortcutKey(Key.DirectionRight, "→", seekDirection = 1),
        ),
        ShortcutCommand.SEEK,
        Res.string.player_shortcut_seek,
        ShortcutAvailability.VIDEO_KEYBOARD,
    ),
    ShortcutDefinition(
        listOf(letterKey(Key.K, "K", 'л')),
        ShortcutCommand.PLAY_PAUSE,
        Res.string.player_shortcut_play_pause,
    ),
    ShortcutDefinition(
        listOf(ShortcutKey(Key.Spacebar, "Space", labelResource = Res.string.player_shortcut_space)),
        ShortcutCommand.PLAY_PAUSE,
        Res.string.player_shortcut_play_pause,
        ShortcutAvailability.VIDEO,
    ),
    ShortcutDefinition(
        listOf(letterKey(Key.M, "M", 'ь')),
        ShortcutCommand.MUTE,
        Res.string.player_shortcut_mute,
    ),
    ShortcutDefinition(
        listOf(letterKey(Key.C, "C", 'с')),
        ShortcutCommand.SUBTITLES,
        Res.string.player_shortcut_subtitles,
    ),
    ShortcutDefinition(
        listOf(letterKey(Key.F, "F", 'а')),
        ShortcutCommand.FULLSCREEN,
        Res.string.player_keyboard_shortcuts_fullscreen,
        ShortcutAvailability.FULLSCREEN_SUPPORTED,
        immersiveDescription = Res.string.player_shortcut_toggle_system_bars,
    ),
    ShortcutDefinition(
        listOf(ShortcutKey(Key.Escape, "Esc")),
        ShortcutCommand.EXIT_FULLSCREEN,
        Res.string.player_shortcut_exit_fullscreen,
        ShortcutAvailability.FULLSCREEN_ACTIVE,
        immersiveDescription = Res.string.player_shortcut_show_system_bars,
    ),
    ShortcutDefinition(listOf(ShortcutKey(Key.F1, "F1")), ShortcutCommand.HELP, Res.string.player_keyboard_shortcuts),
)

private val shortcutsByKey = buildMap {
    for (definition in shortcutDefinitions) {
        for (binding in definition.keys) put(binding.key, definition to binding.seekDirection)
    }
}

internal val layoutLetterShortcuts = shortcutDefinitions.flatMap { it.keys }.filter { it.physicalLetter }

internal fun shortcutKeyForLocation(eventKey: Key, keyAtLocation: (Key) -> Key?): Key? =
    layoutLetterShortcuts.firstOrNull { keyAtLocation(it.key) == eventKey }?.key

internal fun shortcutKeyForLayoutCharacter(character: Char): Key? {
    val lowercase = character.lowercaseChar()
    return layoutLetterShortcuts.firstOrNull {
        it.cyrillicAlias == lowercase || it.label.singleOrNull()?.lowercaseChar() == lowercase
    }?.key
}

internal fun shortcutHelp(fullscreenAvailable: Boolean): List<ShortcutDefinition> {
    // Show commands for all focus states and for fullscreen when the platform supports it.
    val fullscreenMode = if (fullscreenAvailable) FullscreenMode.FULLSCREEN else FullscreenMode.UNAVAILABLE
    return shortcutDefinitions.filter {
        it.availability.allows(videoFocused = true, fromDpad = false, fullscreenMode = fullscreenMode)
    }
}

internal fun shortcutFor(
    key: Key,
    videoFocused: Boolean,
    step: Int,
    fromDpad: Boolean = false,
    fullscreenMode: FullscreenMode = FullscreenMode.UNAVAILABLE,
): PlayerShortcut? {
    val (definition, direction) = shortcutsByKey[key] ?: return null
    if (!definition.availability.allows(videoFocused, fromDpad, fullscreenMode)) return null
    return PlayerShortcut(definition.command, direction * definition.seekSeconds(step))
}

internal fun subtitleToEnable(tracks: List<TrackInfo>, previousId: String?, preferredLanguage: String?): TrackInfo? =
    tracks.firstOrNull { it.id == previousId }
        ?: tracks.firstOrNull { !preferredLanguage.isNullOrBlank() && preferredLanguage.equals(it.language, true) }
        ?: tracks.firstOrNull()

internal fun PlayerState.relativeSeekTarget(seconds: Int): Long? {
    if (!canSeek()) return null
    val target = (positionMs + seconds * 1_000L).coerceAtLeast(0)
    return if (durationMs > 0) target.coerceAtMost(durationMs) else target
}

internal expect fun KeyEvent.isDpadInput(): Boolean

internal expect fun KeyEvent.shortcutKey(): Key

internal fun Key.isDirectionKey(): Boolean = when (this) {
    Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> true
    else -> false
}

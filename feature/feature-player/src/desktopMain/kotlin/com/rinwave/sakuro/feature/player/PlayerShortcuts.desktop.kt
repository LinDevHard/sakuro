package com.rinwave.sakuro.feature.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.utf16CodePoint
import java.awt.event.KeyEvent as AwtKeyEvent

internal actual fun KeyEvent.isDpadInput(): Boolean = false

private val localizedShortcutKeyCodes = buildMap {
    for (binding in layoutLetterShortcuts) {
        val character = binding.cyrillicAlias ?: continue
        val code = AwtKeyEvent.getExtendedKeyCodeForChar(character.code)
        if (code != AwtKeyEvent.VK_UNDEFINED) put(code, binding.key)
    }
}

internal actual fun KeyEvent.shortcutKey(): Key =
    shortcutKeyForLayoutCharacter(utf16CodePoint.toChar()) ?: localizedShortcutKeyCodes[key.nativeKeyCode] ?: key

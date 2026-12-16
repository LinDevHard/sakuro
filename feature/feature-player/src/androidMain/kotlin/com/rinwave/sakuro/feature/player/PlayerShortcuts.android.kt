package com.rinwave.sakuro.feature.player

import android.os.Build
import android.view.InputDevice
import android.view.KeyEvent.KEYCODE_UNKNOWN
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.utf16CodePoint

internal actual fun KeyEvent.isDpadInput(): Boolean =
    nativeKeyEvent.isFromSource(InputDevice.SOURCE_DPAD) ||
        nativeKeyEvent.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
        nativeKeyEvent.device?.keyboardType == InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC

internal actual fun KeyEvent.shortcutKey(): Key =
    physicalShortcutKey() ?: shortcutKeyForLayoutCharacter(utf16CodePoint.toChar()) ?: key

private fun KeyEvent.physicalShortcutKey(): Key? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val event = nativeKeyEvent
    val device = event.device ?: return null
    if (event.scanCode == 0 || event.keyCode == KEYCODE_UNKNOWN) return null
    return shortcutKeyForLocation(key) { location ->
        val mappedCode = device.getKeyCodeForKeyLocation(location.nativeKeyCode)
        if (mappedCode == KEYCODE_UNKNOWN) null else Key(mappedCode)
    }
}

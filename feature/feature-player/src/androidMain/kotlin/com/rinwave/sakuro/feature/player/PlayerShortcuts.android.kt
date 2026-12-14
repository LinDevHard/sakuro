package com.rinwave.sakuro.feature.player

import android.view.InputDevice
import androidx.compose.ui.input.key.KeyEvent

internal actual fun KeyEvent.isDpadInput(): Boolean =
    nativeKeyEvent.isFromSource(InputDevice.SOURCE_DPAD) ||
        nativeKeyEvent.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
        nativeKeyEvent.device?.keyboardType == InputDevice.KEYBOARD_TYPE_NON_ALPHABETIC

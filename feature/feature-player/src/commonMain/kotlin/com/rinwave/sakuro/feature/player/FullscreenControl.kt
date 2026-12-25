package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Android hides the system bars itself, desktop asks its host window. */
internal class FullscreenControl(val mode: FullscreenMode, private val onSet: (Boolean) -> Unit) {
    val isOn: Boolean get() = mode == FullscreenMode.FULLSCREEN

    fun set(enabled: Boolean): ShortcutFeedback {
        onSet(enabled)
        return fullscreenFeedback(enabled, systemBars = supportsImmersiveMode)
    }
}

/** Starts with the system bars hidden; in PiP they are the business of the app underneath. */
@Composable
internal fun rememberFullscreenControl(
    component: PlayerComponent,
    inPip: Boolean,
    onToggleFullscreen: (() -> Unit)?,
    onExitFullscreen: (() -> Unit)?,
): FullscreenControl {
    var immersive by remember(component) { mutableStateOf(true) }
    ImmersiveMode(enabled = immersive && !inPip)
    val canExit = if (supportsImmersiveMode) immersive else onExitFullscreen != null
    val mode = when {
        canExit -> FullscreenMode.FULLSCREEN
        supportsImmersiveMode || onToggleFullscreen != null -> FullscreenMode.WINDOWED
        else -> FullscreenMode.UNAVAILABLE
    }
    return FullscreenControl(mode) { enabled ->
        when {
            supportsImmersiveMode -> immersive = enabled
            enabled -> onToggleFullscreen?.invoke()
            else -> onExitFullscreen?.invoke()
        }
    }
}

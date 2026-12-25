package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.feature.player.PlayerScreenState
import com.rinwave.sakuro.feature.player.canSeek

internal data class PlayerTapSettings(
    val doubleTapSeek: Boolean,
    val doubleTapPlayPause: Boolean,
    val longPressSpeedUp: Boolean,
    val seekStepSec: Int,
)

/** Tap toggles controls, double tap seeks or pauses, long press speeds up. */
internal fun Modifier.playerTaps(
    settings: PlayerTapSettings,
    ui: PlayerScreenState,
    engine: PlayerEngine,
    zoom: ZoomController,
    haptics: HapticFeedback,
): Modifier = pointerInput(zoom, settings) {
    // A disabled double tap is passed as null so single taps answer without the
    // double-tap timeout; with seek off, a double tap anywhere toggles play/pause.
    val doubleTapEnabled = settings.doubleTapSeek || settings.doubleTapPlayPause
    val onDoubleTap: (Offset) -> Unit = { offset ->
        val seekable = settings.doubleTapSeek && engine.state.value.canSeek()
        val yFraction = (offset.y / size.height).coerceIn(0f, 1f)
        when {
            seekable && offset.x < size.width / 3f -> {
                if (ui.seekWithIndicator(-settings.seekStepSec, yFraction)) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }

            seekable && offset.x > size.width * 2f / 3f -> {
                if (ui.seekWithIndicator(settings.seekStepSec, yFraction)) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }

            zoom.value.scale > 1f && offset.x in size.width / 3f..size.width * 2f / 3f -> {
                zoom.reset()
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }

            settings.doubleTapPlayPause -> {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (engine.state.value.isPlaying) engine.pause() else engine.play()
            }

            else -> Unit
        }
    }
    val onLongPress: (Offset) -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        ui.startSpeedBoost()
    }
    detectTapGestures(
        onTap = { ui.toggleControls() },
        onDoubleTap = onDoubleTap.takeIf { doubleTapEnabled },
        onLongPress = onLongPress.takeIf { settings.longPressSpeedUp },
        onPress = {
            tryAwaitRelease()
            ui.stopSpeedBoost()
        },
    )
}

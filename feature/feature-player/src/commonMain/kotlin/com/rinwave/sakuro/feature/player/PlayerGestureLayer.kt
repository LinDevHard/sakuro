package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.rinwave.sakuro.feature.player.gestures.PlayerGestureConfig
import com.rinwave.sakuro.feature.player.gestures.PlayerSwipes
import com.rinwave.sakuro.feature.player.gestures.PlayerTapSettings
import com.rinwave.sakuro.feature.player.gestures.ZoomController
import com.rinwave.sakuro.feature.player.gestures.detectPlayerGestures
import com.rinwave.sakuro.feature.player.gestures.playerTaps
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_controls_hide
import com.rinwave.sakuro.feature.player.resources.player_controls_show
import com.rinwave.sakuro.feature.player.resources.player_video
import org.jetbrains.compose.resources.stringResource

/** The touch surface over the video, which also takes the keyboard focus. */
@Composable
internal fun PlayerGestureLayer(
    component: PlayerComponent,
    ui: PlayerScreenState,
    mode: PlayerScreenMode,
    zoom: ZoomController,
    canSeek: Boolean,
    enterPip: (() -> Unit)?,
) {
    val settings = component.settings
    val enabled by settings.gesturesEnabled.collectAsState()
    val brightness by settings.gestureBrightness.collectAsState()
    val volume by settings.gestureVolume.collectAsState()
    val seek by settings.gestureSeek.collectAsState()
    val pinch by settings.gestureZoom.collectAsState()
    val pip by settings.gesturePip.collectAsState()
    val doubleTapSeek by settings.doubleTapSeek.collectAsState()
    val doubleTapPlayPause by settings.doubleTapPlayPause.collectAsState()
    val longPressSpeedUp by settings.longPressSpeedUp.collectAsState()
    val seekStepSec by settings.seekStepSec.collectAsState()
    val systemControls = rememberPlayerSystemControls()
    val haptics = LocalHapticFeedback.current

    val swipes = PlayerGestureConfig(
        seek = seek && canSeek,
        brightness = brightness,
        volume = volume,
        zoom = pinch,
        pip = pip && enterPip != null,
    )
    Box(
        Modifier
            .fillMaxSize()
            .then(if (mode.showsActions) toggleControlsAction(ui) else Modifier)
            .focusRequester(ui.videoFocus)
            .onFocusChanged { ui.videoFocused = it.isFocused }
            .focusable(enabled = mode.acceptsShortcuts)
            .playerTaps(
                PlayerTapSettings(doubleTapSeek, doubleTapPlayPause, longPressSpeedUp, seekStepSec),
                ui,
                component.playback,
                zoom,
                haptics,
            )
            .pointerInput(zoom, enabled, swipes, enterPip) {
                if (!enabled) return@pointerInput
                val callbacks = PlayerSwipes(
                    ui = ui,
                    playback = component.playback,
                    zoom = zoom,
                    systemControls = systemControls,
                    haptics = haptics,
                    sensitivity = { settings.gestureSensitivity.value },
                    size = { size },
                    enterPip = enterPip,
                )
                detectPlayerGestures(swipes, callbacks)
            },
    )
}

/** A screen reader has no taps on the picture, so the same is offered as an action. */
@Composable
private fun toggleControlsAction(ui: PlayerScreenState): Modifier {
    val videoLabel = stringResource(Res.string.player_video)
    val toggleLabel = stringResource(
        if (ui.controlsVisible) Res.string.player_controls_hide else Res.string.player_controls_show,
    )
    return Modifier.semantics {
        contentDescription = videoLabel
        onClick(toggleLabel) {
            ui.toggleControls()
            true
        }
    }
}

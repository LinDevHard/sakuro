package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Vibrate
import com.rinwave.sakuro.core.designsystem.PanelDivider
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SettingSliderRow
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.designsystem.SettingsPanel
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.formatMultiplier
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.settings_double_tap_play_pause
import com.rinwave.sakuro.feature.settings.resources.settings_double_tap_play_pause_desc
import com.rinwave.sakuro.feature.settings.resources.settings_double_tap_seek
import com.rinwave.sakuro.feature.settings.resources.settings_double_tap_seek_desc
import com.rinwave.sakuro.feature.settings.resources.settings_feedback
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_brightness
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_brightness_desc
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_pip
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_pip_desc
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_seek
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_seek_desc
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_volume
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_volume_desc
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_zoom
import com.rinwave.sakuro.feature.settings.resources.settings_gesture_zoom_desc
import com.rinwave.sakuro.feature.settings.resources.settings_long_press_speed
import com.rinwave.sakuro.feature.settings.resources.settings_long_press_speed_desc
import com.rinwave.sakuro.feature.settings.resources.settings_long_press_speed_value
import com.rinwave.sakuro.feature.settings.resources.settings_player_gestures
import com.rinwave.sakuro.feature.settings.resources.settings_player_gestures_desc
import com.rinwave.sakuro.feature.settings.resources.settings_player_haptics
import com.rinwave.sakuro.feature.settings.resources.settings_player_haptics_desc
import com.rinwave.sakuro.feature.settings.resources.settings_seek_step
import com.rinwave.sakuro.feature.settings.resources.settings_seek_step_desc
import com.rinwave.sakuro.feature.settings.resources.settings_seek_step_value
import com.rinwave.sakuro.feature.settings.resources.settings_swipe_sensitivity
import com.rinwave.sakuro.feature.settings.resources.settings_swipes
import com.rinwave.sakuro.feature.settings.resources.settings_taps
import org.jetbrains.compose.resources.stringResource

// 0.5×..2× with a 0.25 step gives 5 intermediate slider ticks.
private const val SENSITIVITY_STEPS = 5

@Composable
internal fun ControlsSettingsTab(component: ControlsSettingsComponent) {
    TapSettings(component)
    SwipeSettings(component)
    FeedbackSettings(component)
}

/** Double taps, the seek step they share with the ±seek buttons, and the long-press speed-up. */
@Composable
private fun TapSettings(component: ControlsSettingsComponent) {
    val doubleTapSeek by component.doubleTapSeek.collectAsState()
    val doubleTapPlayPause by component.doubleTapPlayPause.collectAsState()
    val seekStepSec by component.seekStepSec.collectAsState()
    val longPressSpeedUp by component.longPressSpeedUp.collectAsState()
    val longPressSpeed by component.longPressSpeed.collectAsState()

    SettingsPanel(title = stringResource(Res.string.settings_taps), icon = Lucide.Hand) {
        SettingSwitchRow(
            title = stringResource(Res.string.settings_double_tap_seek),
            subtitle = stringResource(Res.string.settings_double_tap_seek_desc),
            checked = doubleTapSeek,
            onCheckedChange = component::setDoubleTapSeek,
        )
        SettingSwitchRow(
            title = stringResource(Res.string.settings_double_tap_play_pause),
            subtitle = stringResource(Res.string.settings_double_tap_play_pause_desc),
            checked = doubleTapPlayPause,
            onCheckedChange = component::setDoubleTapPlayPause,
        )
        ChoiceRow(
            title = stringResource(Res.string.settings_seek_step),
            subtitle = stringResource(Res.string.settings_seek_step_desc),
            options = SakuroSettings.SEEK_STEPS_SEC,
            selected = seekStepSec,
            label = { stringResource(Res.string.settings_seek_step_value, it) },
            onSelect = component::setSeekStepSec,
        )
        PanelDivider()
        SettingSwitchRow(
            title = stringResource(Res.string.settings_long_press_speed),
            subtitle = stringResource(Res.string.settings_long_press_speed_desc),
            checked = longPressSpeedUp,
            onCheckedChange = component::setLongPressSpeedUp,
        )
        ChoiceRow(
            title = stringResource(Res.string.settings_long_press_speed_value),
            options = SakuroSettings.LONG_PRESS_SPEEDS,
            selected = longPressSpeed,
            label = { "${formatMultiplier(it)}×" },
            onSelect = component::setLongPressSpeed,
            enabled = longPressSpeedUp,
        )
    }
}

@Composable
private fun SwipeSettings(component: ControlsSettingsComponent) {
    val gesturesEnabled by component.gesturesEnabled.collectAsState()
    val gestureBrightness by component.gestureBrightness.collectAsState()
    val gestureVolume by component.gestureVolume.collectAsState()
    val gestureSeek by component.gestureSeek.collectAsState()
    val gestureZoom by component.gestureZoom.collectAsState()
    val gesturePip by component.gesturePip.collectAsState()
    val gestureSensitivity by component.gestureSensitivity.collectAsState()

    SettingsPanel(title = stringResource(Res.string.settings_swipes), icon = Lucide.Activity) {
        SettingSwitchRow(
            title = stringResource(Res.string.settings_player_gestures),
            subtitle = stringResource(Res.string.settings_player_gestures_desc),
            checked = gesturesEnabled,
            onCheckedChange = component::setGesturesEnabled,
        )
        PanelDivider()
        SettingSwitchRow(
            title = stringResource(Res.string.settings_gesture_brightness),
            subtitle = stringResource(Res.string.settings_gesture_brightness_desc),
            checked = gestureBrightness,
            onCheckedChange = component::setGestureBrightness,
            enabled = gesturesEnabled,
            inset = true,
        )
        SettingSwitchRow(
            title = stringResource(Res.string.settings_gesture_volume),
            subtitle = stringResource(Res.string.settings_gesture_volume_desc),
            checked = gestureVolume,
            onCheckedChange = component::setGestureVolume,
            enabled = gesturesEnabled,
            inset = true,
        )
        SettingSwitchRow(
            title = stringResource(Res.string.settings_gesture_seek),
            subtitle = stringResource(Res.string.settings_gesture_seek_desc),
            checked = gestureSeek,
            onCheckedChange = component::setGestureSeek,
            enabled = gesturesEnabled,
            inset = true,
        )
        SettingSwitchRow(
            title = stringResource(Res.string.settings_gesture_zoom),
            subtitle = stringResource(Res.string.settings_gesture_zoom_desc),
            checked = gestureZoom,
            onCheckedChange = component::setGestureZoom,
            enabled = gesturesEnabled,
            inset = true,
        )
        SettingSwitchRow(
            title = stringResource(Res.string.settings_gesture_pip),
            subtitle = stringResource(Res.string.settings_gesture_pip_desc),
            checked = gesturePip,
            onCheckedChange = component::setGesturePip,
            enabled = gesturesEnabled,
            inset = true,
        )
        PanelDivider()
        SettingSliderRow(
            title = stringResource(Res.string.settings_swipe_sensitivity),
            valueText = "${formatMultiplier(gestureSensitivity)}×",
            value = gestureSensitivity,
            valueRange = SakuroSettings.SENSITIVITY_MIN..SakuroSettings.SENSITIVITY_MAX,
            steps = SENSITIVITY_STEPS,
            enabled = gesturesEnabled,
            onValueChange = component::setGestureSensitivity,
        )
    }
}

@Composable
private fun FeedbackSettings(component: ControlsSettingsComponent) {
    val playerHaptics by component.playerHaptics.collectAsState()
    SettingsPanel(title = stringResource(Res.string.settings_feedback), icon = Lucide.Vibrate) {
        SettingSwitchRow(
            title = stringResource(Res.string.settings_player_haptics),
            subtitle = stringResource(Res.string.settings_player_haptics_desc),
            checked = playerHaptics,
            onCheckedChange = component::setPlayerHaptics,
        )
    }
}

/** A titled row of single-choice chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, color = if (enabled) SakuroColors.TextPrimary else SakuroColors.TextMuted)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SakuroColors.TextMuted,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    enabled = enabled,
                    label = { Text(label(option)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SakuroColors.GlowMagenta.copy(alpha = 0.35f),
                        selectedLabelColor = SakuroColors.AccentSakura,
                    ),
                )
            }
        }
    }
}

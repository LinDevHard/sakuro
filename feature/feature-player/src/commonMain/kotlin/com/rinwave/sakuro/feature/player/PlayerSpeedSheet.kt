package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import com.rinwave.sakuro.core.designsystem.SakuroChipGroup
import com.rinwave.sakuro.core.designsystem.SectionLabel
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_playback_speed
import kotlin.math.abs
import kotlin.math.roundToInt

private val PLAYBACK_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)

internal fun formatPlaybackSpeed(speed: Float): String = when {
    abs(speed - 1.75f) < 0.01f -> "1.75×"
    abs(speed - 1.5f) < 0.01f -> "1.5×"
    abs(speed - 1f) < 0.01f -> "1.0×"
    abs(speed - 2f) < 0.01f -> "2.0×"
    abs(speed - 3f) < 0.01f -> "3.0×"
    else -> "${(speed * 100f).roundToInt() / 100f}×"
}

@Composable
internal fun SpeedOptions(currentSpeed: Float, onSpeedSelected: (Float) -> Unit) {
    SectionLabel(Res.string.player_playback_speed)
    SakuroChipGroup(
        options = PLAYBACK_SPEED_OPTIONS,
        selected = PLAYBACK_SPEED_OPTIONS.firstOrNull { abs(currentSpeed - it) < 0.01f },
        onSelect = onSpeedSelected,
        label = { formatPlaybackSpeed(it) },
    )
}

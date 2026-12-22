package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedOptions(currentSpeed: Float, onSpeedSelected: (Float) -> Unit) {
    SectionLabel(Res.string.player_playback_speed)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PLAYBACK_SPEED_OPTIONS.forEach { speed ->
            FilterChip(
                selected = abs(currentSpeed - speed) < 0.01f,
                onClick = { onSpeedSelected(speed) },
                label = { Text(formatPlaybackSpeed(speed)) },
                colors = playerChipColors(),
            )
        }
    }
}

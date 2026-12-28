package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * A slider under its title and current value. Turn [highlighted] off to mute
 * the value, for example while it still is the default one.
 */
@Composable
fun SakuroSlider(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    steps: Int = 0,
    enabled: Boolean = true,
    highlighted: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val lit = enabled && highlighted
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = SakuroSpacing.sm)) {
                Text(
                    title,
                    color = if (enabled) SakuroColors.TextPrimary else SakuroColors.TextMuted,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (!description.isNullOrEmpty()) {
                    Text(description, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Surface(
                color = SakuroColors.AccentSakura.copy(alpha = if (lit) 0.16f else 0.06f),
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                Text(
                    valueText,
                    color = if (lit) SakuroColors.AccentSakura else SakuroColors.TextMuted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xxs),
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            // The texts above are separate nodes: name the slider itself for screen readers.
            modifier = Modifier.semantics {
                contentDescription = title
                stateDescription = valueText
            },
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = SakuroColors.AccentSakura,
                activeTrackColor = SakuroColors.GlowMagenta,
                inactiveTrackColor = SakuroColors.Twilight.copy(alpha = 0.5f),
            ),
        )
    }
}

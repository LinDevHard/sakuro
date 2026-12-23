package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import com.rinwave.sakuro.core.designsystem.SakuroChip
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.ui.displayDescription
import com.rinwave.sakuro.core.ui.displayName
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.core.upscale.ShaderTunable
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_pin_desc
import com.rinwave.sakuro.feature.player.resources.player_pin_title
import com.rinwave.sakuro.feature.player.resources.player_shader_direct
import com.rinwave.sakuro.feature.player.resources.player_shader_none
import com.rinwave.sakuro.feature.player.resources.player_upscale_preset
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun PresetOptions(
    component: PlayerComponent,
    activePresetId: String?,
    compare: CompareControl?,
    gain: String?,
) {
    val presets by component.presets.collectAsState()
    val live by component.liveShader.collectAsState()
    if (compare != null) CompareButton(compare, gain)
    SectionLabel(Res.string.player_upscale_preset)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs)) {
        presets.forEach { preset ->
            key(preset.id) {
                SakuroChoice(
                    preset.displayName(),
                    preset.id == activePresetId && live == null,
                    preset.displayDescription(),
                ) { component.applyPreset(preset.id) }
            }
        }
    }
    LiveShaderSection(component, live)
    PinRow(component)
}

/** Preset pinning for a file: the pin has priority over the global default and Auto. */
@Composable
private fun PinRow(component: PlayerComponent) {
    val isPinned by component.isPinned.collectAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { component.togglePinned() }
            .padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
    ) {
        Icon(
            Lucide.Pin,
            null,
            tint = if (isPinned) SakuroColors.AccentSakura else SakuroColors.TextMuted,
            modifier = Modifier.size(SakuroSize.icon),
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.player_pin_title),
                color = SakuroColors.TextPrimary,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(Res.string.player_pin_desc),
                color = SakuroColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(
            checked = isPinned,
            onCheckedChange = { component.togglePinned() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = SakuroColors.AccentSakura,
                checkedTrackColor = SakuroColors.GlowMagenta.copy(alpha = 0.5f),
            ),
        )
    }
}

/**
 * Applies a shader straight from the player, no preset needed, and exposes its
 * `//!PARAM` values as live sliders. Handy for judging a shader (or a value)
 * by eye before committing it to a preset.
 *
 * A change re-applies the chain; on Media3 that re-prepares the item, so the
 * picture blinks — mpv swaps it in place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveShaderSection(component: PlayerComponent, live: LiveShader?) {
    val files by component.shaderFiles.collectAsState()
    if (files.isEmpty()) return
    val tunables = remember(live?.fileName) {
        live?.let { component.shaderInspector.tunables(it.fileName) }.orEmpty()
    }

    Text(
        stringResource(Res.string.player_shader_direct),
        style = MaterialTheme.typography.titleSmall,
        color = SakuroColors.AccentLavender,
        modifier = Modifier.padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xs),
    )
    FlowRow(
        Modifier.padding(horizontal = SakuroSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
    ) {
        SakuroChip(
            selected = live == null,
            onClick = { component.applyShader(null) },
            label = { Text(stringResource(Res.string.player_shader_none)) },
        )
        files.forEach { file ->
            SakuroChip(
                selected = live?.fileName == file,
                onClick = { component.applyShader(file) },
                label = { Text(BundledShaders.byFileName(file)?.displayName ?: file) },
            )
        }
    }
    for (tunable in tunables) {
        val value = live?.params?.get(tunable.name) ?: tunable.default
        Column(Modifier.padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tunable.name,
                    color = SakuroColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatTunable(tunable, value),
                    color = SakuroColors.AccentSakura,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Slider(
                value = value,
                onValueChange = { component.setShaderParam(tunable.name, tunable.clamp(it)) },
                valueRange = tunable.range,
                steps = tunable.steps,
                colors = SliderDefaults.colors(
                    thumbColor = SakuroColors.AccentSakura,
                    activeTrackColor = SakuroColors.GlowMagenta,
                    inactiveTrackColor = SakuroColors.Twilight.copy(alpha = 0.5f),
                ),
            )
        }
    }
}

private fun formatTunable(tunable: ShaderTunable, value: Float): String =
    if (tunable.integral) {
        value.roundToInt().toString()
    } else {
        ((value * TUNABLE_ROUND).roundToInt() / TUNABLE_ROUND).toString()
    }

private const val TUNABLE_ROUND = 100f

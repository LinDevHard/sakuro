package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pin
import com.rinwave.sakuro.core.designsystem.SakuroChipGroup
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSlider
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SectionLabel
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.ui.displayDescription
import com.rinwave.sakuro.core.ui.displayName
import com.rinwave.sakuro.core.ui.formatValue
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_pin_desc
import com.rinwave.sakuro.feature.player.resources.player_pin_title
import com.rinwave.sakuro.feature.player.resources.player_shader_direct
import com.rinwave.sakuro.feature.player.resources.player_shader_none
import com.rinwave.sakuro.feature.player.resources.player_upscale_preset
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PresetOptions(
    component: PlayerComponent,
    activePresetId: String?,
    compare: CompareControl?,
    gain: String?,
) {
    val presets by component.upscale.presets.collectAsState()
    val live by component.upscale.liveShader.collectAsState()
    if (compare != null) CompareButton(compare, gain)
    SectionLabel(Res.string.player_upscale_preset)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs)) {
        presets.forEach { preset ->
            key(preset.id) {
                SakuroChoice(
                    preset.displayName(),
                    preset.id == activePresetId && live == null,
                    preset.displayDescription(),
                ) { component.upscale.applyPreset(preset.id) }
            }
        }
    }
    LiveShaderSection(component, live)
    PinRow(component)
}

/** Preset pinning for a file: the pin has priority over the global default and Auto. */
@Composable
private fun PinRow(component: PlayerComponent) {
    val isPinned by component.upscale.isPinned.collectAsState()
    SettingSwitchRow(
        title = stringResource(Res.string.player_pin_title),
        subtitle = stringResource(Res.string.player_pin_desc),
        checked = isPinned,
        onCheckedChange = { component.upscale.togglePinned() },
        icon = Lucide.Pin,
    )
}

/**
 * Applies a shader straight from the player, no preset needed, and exposes its
 * `//!PARAM` values as live sliders. Handy for judging a shader (or a value)
 * by eye before committing it to a preset.
 *
 * A change re-applies the chain; on Media3 that re-prepares the item, so the
 * picture blinks — mpv swaps it in place.
 */
@Composable
private fun LiveShaderSection(component: PlayerComponent, live: LiveShader?) {
    val files by component.upscale.shaderFiles.collectAsState()
    if (files.isEmpty()) return
    val tunables = remember(live?.fileName) {
        live?.let { component.shaderInspector.tunables(it.fileName) }.orEmpty()
    }

    Text(
        stringResource(Res.string.player_shader_direct),
        style = MaterialTheme.typography.titleSmall,
        color = SakuroColors.AccentLavender,
        modifier = Modifier.padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xs)
            .semantics { heading() },
    )
    SakuroChipGroup(
        options = listOf<String?>(null) + files,
        selected = live?.fileName,
        onSelect = component.upscale::applyShader,
        label = { file ->
            if (file == null) {
                stringResource(Res.string.player_shader_none)
            } else {
                BundledShaders.byFileName(file)?.displayName ?: file
            }
        },
        modifier = Modifier.padding(horizontal = SakuroSpacing.sm),
    )
    for (tunable in tunables) {
        val value = live?.params?.get(tunable.name) ?: tunable.default
        SakuroSlider(
            title = tunable.name,
            valueText = tunable.formatValue(value),
            value = value,
            valueRange = tunable.range,
            onValueChange = { component.upscale.setShaderParam(tunable.name, tunable.clamp(it)) },
            modifier = Modifier.padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xxs),
            steps = tunable.steps,
        )
    }
}

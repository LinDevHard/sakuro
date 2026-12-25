package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSlider
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.ui.formatValue
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.core.upscale.ShaderInspector
import com.rinwave.sakuro.core.upscale.ShaderTunable
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.preset_shader_tunables
import com.rinwave.sakuro.feature.settings.resources.preset_shader_tunables_hint
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/**
 * Live `//!PARAM` controls for every shader of a chain: one slider per tunable,
 * grouped by shader. Only changed values are reported back — [values] holds
 * overrides by file name then param name, exactly what a profile stores.
 */
@Composable
internal fun ShaderTunablesEditor(
    chain: List<String>,
    inspector: ShaderInspector,
    values: Map<String, Map<String, Float>>,
    onChange: (file: String, param: String, value: Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Parsing touches the file system; keep it off recomposition.
    val tunables = remember(chain, inspector) { chain.associateWith { inspector.tunables(it) } }
    if (tunables.values.all { it.isEmpty() }) return

    Column(modifier) {
        Text(
            stringResource(Res.string.preset_shader_tunables),
            style = MaterialTheme.typography.labelLarge,
            color = SakuroColors.AccentLavender,
            modifier = Modifier.padding(top = SakuroSpacing.md),
        )
        Text(
            stringResource(Res.string.preset_shader_tunables_hint),
            style = MaterialTheme.typography.bodySmall,
            color = SakuroColors.TextMuted,
        )
        for (file in chain) {
            val params = tunables[file].orEmpty()
            if (params.isEmpty()) continue
            Text(
                BundledShaders.byFileName(file)?.displayName ?: file,
                style = MaterialTheme.typography.labelMedium,
                color = SakuroColors.TextPrimary,
                modifier = Modifier.padding(top = SakuroSpacing.sm),
            )
            for (param in params) {
                TunableSlider(
                    tunable = param,
                    value = values[file]?.get(param.name) ?: param.default,
                    onChange = { onChange(file, param.name, it) },
                )
            }
        }
    }
}

@Composable
private fun TunableSlider(tunable: ShaderTunable, value: Float, onChange: (Float?) -> Unit) {
    val changed = abs(value - tunable.default) > EPSILON
    Column(Modifier.fillMaxWidth().padding(top = SakuroSpacing.xs)) {
        SakuroSlider(
            title = tunable.name,
            valueText = tunable.formatValue(value),
            value = value,
            valueRange = tunable.range,
            onValueChange = { onChange(tunable.clamp(it)) },
            description = tunable.description,
            steps = tunable.steps,
            highlighted = changed,
        )
        if (changed) {
            // Clearing an override is how a param returns to the shader's default.
            TextButton(onClick = { onChange(null) }) {
                Text(
                    stringResource(SakuroStrings.reset),
                    color = SakuroColors.TextMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

private const val EPSILON = 0.0001f

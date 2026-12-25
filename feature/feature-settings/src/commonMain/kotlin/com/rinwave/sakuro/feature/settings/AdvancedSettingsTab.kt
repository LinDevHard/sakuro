package com.rinwave.sakuro.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import com.rinwave.sakuro.core.designsystem.PanelDivider
import com.rinwave.sakuro.core.designsystem.SakuroNavRow
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.designsystem.SettingsPanel
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.settings_adaptive_desc
import com.rinwave.sakuro.feature.settings.resources.settings_adaptive_title
import com.rinwave.sakuro.feature.settings.resources.settings_bench
import com.rinwave.sakuro.feature.settings.resources.settings_bench_desc
import com.rinwave.sakuro.feature.settings.resources.settings_debug_overlay
import com.rinwave.sakuro.feature.settings.resources.settings_debug_overlay_desc
import com.rinwave.sakuro.feature.settings.resources.settings_display_limit_desc
import com.rinwave.sakuro.feature.settings.resources.settings_display_limit_title
import com.rinwave.sakuro.feature.settings.resources.settings_quality_mode
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AdvancedSettingsTab(component: AdvancedSettingsComponent) {
    val adaptiveEnabled by component.adaptiveEnabled.collectAsState()
    val debugOverlay by component.debugOverlay.collectAsState()
    val displayLimit by component.upscaleDisplayLimit.collectAsState()

    SettingsPanel(title = stringResource(Res.string.settings_quality_mode), icon = Lucide.Settings) {
        SettingSwitchRow(
            title = stringResource(Res.string.settings_adaptive_title),
            subtitle = stringResource(Res.string.settings_adaptive_desc),
            checked = adaptiveEnabled,
            onCheckedChange = component::setAdaptiveEnabled,
        )
        PanelDivider()
        SettingSwitchRow(
            title = stringResource(Res.string.settings_display_limit_title),
            subtitle = stringResource(Res.string.settings_display_limit_desc),
            checked = displayLimit,
            onCheckedChange = component::setUpscaleDisplayLimit,
        )
        PanelDivider()
        SettingSwitchRow(
            title = stringResource(Res.string.settings_debug_overlay),
            subtitle = stringResource(Res.string.settings_debug_overlay_desc),
            checked = debugOverlay,
            onCheckedChange = component::setDebugOverlay,
        )
    }

    SettingsPanel(title = stringResource(Res.string.settings_bench), icon = Lucide.Gauge) {
        SakuroNavRow(
            title = stringResource(Res.string.settings_bench),
            subtitle = stringResource(Res.string.settings_bench_desc),
            onClick = component.onOpenBench,
        )
    }
}

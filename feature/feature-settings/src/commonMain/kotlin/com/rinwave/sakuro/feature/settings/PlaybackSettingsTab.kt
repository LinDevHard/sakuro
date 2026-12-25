package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.HardDrive
import com.composables.icons.lucide.Headphones
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.rinwave.sakuro.core.designsystem.PanelDivider
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.SakuroTextField
import com.rinwave.sakuro.core.designsystem.SettingChoiceRow
import com.rinwave.sakuro.core.designsystem.SettingSliderRow
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.designsystem.SettingsPanel
import com.rinwave.sakuro.core.designsystem.formatSigned
import com.rinwave.sakuro.core.designsystem.formatSize
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.FrameRateMatching
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.MediaCache
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.SharedStrings
import com.rinwave.sakuro.core.ui.hint
import com.rinwave.sakuro.core.ui.label
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.settings_ass_renderer
import com.rinwave.sakuro.feature.settings.resources.settings_ass_renderer_hint
import com.rinwave.sakuro.feature.settings.resources.settings_audio
import com.rinwave.sakuro.feature.settings.resources.settings_audio_delay
import com.rinwave.sakuro.feature.settings.resources.settings_audio_delay_hint
import com.rinwave.sakuro.feature.settings.resources.settings_audio_earlier
import com.rinwave.sakuro.feature.settings.resources.settings_audio_later
import com.rinwave.sakuro.feature.settings.resources.settings_background_playback
import com.rinwave.sakuro.feature.settings.resources.settings_background_playback_hint
import com.rinwave.sakuro.feature.settings.resources.settings_background_playback_limited_hint
import com.rinwave.sakuro.feature.settings.resources.settings_cache
import com.rinwave.sakuro.feature.settings.resources.settings_cache_clear
import com.rinwave.sakuro.feature.settings.resources.settings_cache_hint
import com.rinwave.sakuro.feature.settings.resources.settings_cache_off
import com.rinwave.sakuro.feature.settings.resources.settings_cache_used
import com.rinwave.sakuro.feature.settings.resources.settings_display
import com.rinwave.sakuro.feature.settings.resources.settings_engine
import com.rinwave.sakuro.feature.settings.resources.settings_frame_rate
import com.rinwave.sakuro.feature.settings.resources.settings_frame_rate_always
import com.rinwave.sakuro.feature.settings.resources.settings_frame_rate_hint
import com.rinwave.sakuro.feature.settings.resources.settings_frame_rate_off
import com.rinwave.sakuro.feature.settings.resources.settings_frame_rate_seamless
import com.rinwave.sakuro.feature.settings.resources.settings_scene_accent
import com.rinwave.sakuro.feature.settings.resources.settings_scene_accent_hint
import com.rinwave.sakuro.feature.settings.resources.settings_software_audio
import com.rinwave.sakuro.feature.settings.resources.settings_software_audio_hint
import com.rinwave.sakuro.feature.settings.resources.settings_streaming
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_background_hint
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_delay
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_delay_hint
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_earlier
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_language
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_language_hint
import com.rinwave.sakuro.feature.settings.resources.settings_subtitle_later
import com.rinwave.sakuro.feature.settings.resources.settings_subtitles
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaybackSettingsTab(component: PlaybackSettingsComponent) {
    val savedEngine by component.engineType.collectAsState()
    val engineType = component.effectiveEngine(savedEngine)

    SettingsPanel(title = stringResource(Res.string.settings_engine), icon = Lucide.Film) {
        Column(
            Modifier.padding(horizontal = SakuroSpacing.xs).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs),
        ) {
            component.availableEngines.forEach { type ->
                SakuroChoice(type.label(), type == engineType, type.hint()) { component.selectEngine(type) }
            }
            if (EngineType.MPV !in component.availableEngines) {
                SakuroChoice(EngineType.MPV.label(), false, EngineType.MPV.hint(), enabled = false) {}
            }
        }
    }
    DisplaySettings(component)
    AudioSettings(component)
    StreamingSettings(component)
    val subtitles by component.subtitlePreferences.collectAsState()
    val assRenderer by component.assRenderer.collectAsState()
    SubtitleSettings(subtitles, component::setSubtitlePreferences, assRenderer, component::setAssRenderer)
}

/** Display refresh rate following the video's frame rate. */
@Composable
private fun DisplaySettings(component: PlaybackSettingsComponent) {
    val matching by component.frameRateMatching.collectAsState()
    SettingsPanel(title = stringResource(Res.string.settings_display), icon = Lucide.Monitor) {
        SettingChoiceRow(
            title = stringResource(Res.string.settings_frame_rate),
            subtitle = stringResource(Res.string.settings_frame_rate_hint),
            options = FrameRateMatching.entries,
            selected = matching,
            label = { option ->
                stringResource(
                    when (option) {
                        FrameRateMatching.OFF -> Res.string.settings_frame_rate_off
                        FrameRateMatching.SEAMLESS -> Res.string.settings_frame_rate_seamless
                        FrameRateMatching.ALWAYS -> Res.string.settings_frame_rate_always
                    },
                )
            },
            onSelect = component::setFrameRateMatching,
        )
        if (component.availableEngines.any { it == EngineType.MEDIA3 || it == EngineType.MPV }) {
            val enabled by component.sceneAccent.collectAsState()
            PanelDivider()
            SettingSwitchRow(
                title = stringResource(Res.string.settings_scene_accent),
                subtitle = stringResource(Res.string.settings_scene_accent_hint),
                checked = enabled,
                onCheckedChange = component::setSceneAccent,
            )
        }
    }
}

/** Audio offset against the picture and the experimental software decoder. */
@Composable
private fun AudioSettings(component: PlaybackSettingsComponent) {
    val delayMs by component.audioDelayMs.collectAsState()
    SettingsPanel(title = stringResource(Res.string.settings_audio), icon = Lucide.Headphones) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs)) {
            Text(
                stringResource(Res.string.settings_audio_delay, formatSigned(delayMs)),
                color = SakuroColors.TextPrimary,
            )
            Text(
                stringResource(Res.string.settings_audio_delay_hint),
                style = MaterialTheme.typography.bodySmall,
                color = SakuroColors.TextMuted,
            )
            Row {
                TextButton(
                    onClick = { component.setAudioDelayMs(delayMs - SakuroSettings.AUDIO_DELAY_STEP_MS) },
                    enabled = delayMs > -SakuroSettings.MAX_AUDIO_DELAY_MS,
                ) { Text(stringResource(Res.string.settings_audio_earlier)) }
                TextButton(onClick = { component.setAudioDelayMs(0) }, enabled = delayMs != 0) {
                    Text(stringResource(SakuroStrings.reset))
                }
                TextButton(
                    onClick = { component.setAudioDelayMs(delayMs + SakuroSettings.AUDIO_DELAY_STEP_MS) },
                    enabled = delayMs < SakuroSettings.MAX_AUDIO_DELAY_MS,
                ) { Text(stringResource(Res.string.settings_audio_later)) }
            }
        }
        if (EngineType.MEDIA3 in component.availableEngines) {
            val softwareAudio by component.preferSoftwareAudio.collectAsState()
            PanelDivider()
            SettingSwitchRow(
                title = stringResource(Res.string.settings_software_audio),
                subtitle = stringResource(Res.string.settings_software_audio_hint),
                checked = softwareAudio,
                onCheckedChange = component::setPreferSoftwareAudio,
            )
        }
    }
}

/** Background playback and the network-stream cache. */
@Composable
private fun StreamingSettings(component: PlaybackSettingsComponent) {
    val engine by component.engineType.collectAsState()
    val background by component.backgroundPlayback.collectAsState()
    val limitMb by component.cacheLimitMb.collectAsState()
    val usedBytes by component.cacheUsedBytes.collectAsState()
    SettingsPanel(title = stringResource(Res.string.settings_streaming), icon = Lucide.HardDrive) {
        SettingSwitchRow(
            title = stringResource(Res.string.settings_background_playback),
            subtitle = stringResource(
                if (component.playsInBackground(engine)) {
                    Res.string.settings_background_playback_hint
                } else {
                    Res.string.settings_background_playback_limited_hint
                },
            ),
            checked = background,
            onCheckedChange = component::setBackgroundPlayback,
        )
        PanelDivider()
        SettingChoiceRow(
            title = stringResource(Res.string.settings_cache),
            subtitle = stringResource(Res.string.settings_cache_hint),
            options = MediaCache.LIMIT_CHOICES_MB,
            selected = limitMb,
            label = { if (it == 0) stringResource(Res.string.settings_cache_off) else formatSize(it * MediaCache.MB) },
            onSelect = component::setCacheLimitMb,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(
                    Res.string.settings_cache_used,
                    if (usedBytes > 0) formatSize(usedBytes) else "0 MB",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = SakuroColors.TextMuted,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = component::clearCache, enabled = usedBytes > 0) {
                Text(stringResource(Res.string.settings_cache_clear))
            }
        }
    }
}

@Composable
private fun SubtitleSettings(
    value: SubtitlePreferences,
    onChange: (SubtitlePreferences) -> Unit,
    assRenderer: Boolean,
    onAssRenderer: (Boolean) -> Unit,
) {
    SettingsPanel(title = stringResource(Res.string.settings_subtitles), icon = Lucide.Film) {
        SettingSwitchRow(
            title = stringResource(Res.string.settings_ass_renderer),
            subtitle = stringResource(Res.string.settings_ass_renderer_hint),
            checked = assRenderer,
            onCheckedChange = onAssRenderer,
        )
        SettingSliderRow(
            title = stringResource(SharedStrings.subtitleFontSize),
            valueText = "${value.fontSizeSp.toInt()} sp",
            value = value.fontSizeSp, valueRange = 12f..48f, steps = 35, enabled = true,
            onValueChange = { onChange(value.copy(fontSizeSp = it)) },
        )
        SettingSwitchRow(
            title = stringResource(SharedStrings.subtitleBackground),
            subtitle = stringResource(Res.string.settings_subtitle_background_hint),
            checked = value.backgroundEnabled,
            onCheckedChange = { onChange(value.copy(backgroundEnabled = it)) },
        )
        SettingSliderRow(
            title = stringResource(SharedStrings.subtitlePosition),
            valueText = "${(value.bottomPaddingFraction * 100).toInt()}%",
            value = value.bottomPaddingFraction, valueRange = 0f..0.4f, steps = 19, enabled = true,
            onValueChange = { onChange(value.copy(bottomPaddingFraction = it)) },
        )
        SubtitleDelaySettings(value, onChange)
        SakuroTextField(
            value = value.preferredLanguage,
            onValueChange = { onChange(value.copy(preferredLanguage = it)) },
            label = stringResource(Res.string.settings_subtitle_language),
            supporting = stringResource(Res.string.settings_subtitle_language_hint),
            modifier = Modifier.padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs),
        )
    }
}

@Composable
private fun SubtitleDelaySettings(value: SubtitlePreferences, onChange: (SubtitlePreferences) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs)) {
        Text(
            stringResource(Res.string.settings_subtitle_delay, value.delayMs.toInt()),
            color = SakuroColors.TextPrimary,
        )
        Text(
            stringResource(Res.string.settings_subtitle_delay_hint),
            style = MaterialTheme.typography.bodySmall, color = SakuroColors.TextMuted,
        )
        Row {
            TextButton(
                onClick = { onChange(value.copy(delayMs = value.delayMs - SubtitlePreferences.DELAY_STEP_MS)) },
                enabled = value.delayMs > -SubtitlePreferences.MAX_DELAY_MS,
            ) { Text(stringResource(Res.string.settings_subtitle_earlier)) }
            TextButton(onClick = { onChange(value.copy(delayMs = 0)) }) {
                Text(stringResource(SakuroStrings.reset))
            }
            TextButton(
                onClick = { onChange(value.copy(delayMs = value.delayMs + SubtitlePreferences.DELAY_STEP_MS)) },
                enabled = value.delayMs < SubtitlePreferences.MAX_DELAY_MS,
            ) { Text(stringResource(Res.string.settings_subtitle_later)) }
        }
    }
}

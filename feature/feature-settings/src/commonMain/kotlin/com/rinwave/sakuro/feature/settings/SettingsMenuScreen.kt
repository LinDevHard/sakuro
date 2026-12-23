package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Captions
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Sparkles
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SettingsTopBar
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.about_version
import com.rinwave.sakuro.feature.settings.resources.catalog_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_library
import com.rinwave.sakuro.feature.settings.resources.online_settings_hint
import com.rinwave.sakuro.feature.settings.resources.settings_about
import com.rinwave.sakuro.feature.settings.resources.settings_controls
import com.rinwave.sakuro.feature.settings.resources.settings_section_about_desc
import com.rinwave.sakuro.feature.settings.resources.settings_section_advanced_desc
import com.rinwave.sakuro.feature.settings.resources.settings_section_controls_desc
import com.rinwave.sakuro.feature.settings.resources.settings_section_playback_desc
import com.rinwave.sakuro.feature.settings.resources.settings_section_upscale_desc
import com.rinwave.sakuro.feature.settings.resources.settings_tab_advanced
import com.rinwave.sakuro.feature.settings.resources.settings_tab_playback
import com.rinwave.sakuro.feature.settings.resources.settings_tab_upscale
import com.rinwave.sakuro.feature.settings.resources.settings_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsMenuScreen(component: SettingsMenuComponent, onOpenSubtitles: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxSize()
            .background(SakuroColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        SettingsTopBar(
            title = stringResource(Res.string.settings_title),
            onBack = component.onBack,
            trailing = { TopBarPill(stringResource(Res.string.about_version, component.version)) },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(top = SakuroSpacing.xxs, bottom = SakuroSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            MenuRow(
                icon = Lucide.Film,
                accent = SakuroColors.AccentSakura,
                title = stringResource(Res.string.settings_tab_playback),
                subtitle = stringResource(Res.string.settings_section_playback_desc),
                onClick = component.onOpenPlayback,
            )
            if (onOpenSubtitles != null) {
                MenuRow(
                    icon = Lucide.Captions,
                    accent = SakuroColors.AccentLavender,
                    title = "OpenSubtitles",
                    subtitle = stringResource(Res.string.online_settings_hint),
                    onClick = onOpenSubtitles,
                )
            }
            MenuRow(
                icon = Lucide.Folder,
                accent = SakuroColors.AccentLavender,
                title = stringResource(Res.string.catalog_library),
                subtitle = stringResource(Res.string.catalog_desc),
                onClick = component.onOpenLibrary,
            )
            MenuRow(
                icon = Lucide.Sparkles,
                accent = SakuroColors.GlowMagenta,
                title = stringResource(Res.string.settings_tab_upscale),
                subtitle = stringResource(Res.string.settings_section_upscale_desc),
                onClick = component.onOpenUpscale,
            )
            MenuRow(
                icon = Lucide.Activity,
                accent = SakuroColors.AccentLavender,
                title = stringResource(Res.string.settings_controls),
                subtitle = stringResource(Res.string.settings_section_controls_desc),
                onClick = component.onOpenControls,
            )
            MenuRow(
                icon = Lucide.Settings,
                accent = SakuroColors.AccentSakura,
                title = stringResource(Res.string.settings_tab_advanced),
                subtitle = stringResource(Res.string.settings_section_advanced_desc),
                onClick = component.onOpenAdvanced,
            )
            MenuRow(
                icon = Lucide.Info,
                accent = SakuroColors.AccentLavender,
                title = stringResource(Res.string.settings_about),
                subtitle = stringResource(Res.string.settings_section_about_desc),
                onClick = component.onOpenAbout,
            )
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        color = SakuroColors.Surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(SakuroSize.hairline, SakuroColors.Twilight.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(SakuroSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = accent.copy(alpha = 0.15f), shape = CircleShape) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(SakuroSpacing.sm).size(SakuroSize.icon),
                )
            }
            Column(Modifier.padding(start = SakuroSpacing.sm).weight(1f)) {
                Text(title, color = SakuroColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
            Icon(
                Lucide.ChevronRight,
                contentDescription = null,
                tint = SakuroColors.TextMuted,
                modifier = Modifier.size(SakuroSize.icon),
            )
        }
    }
}

package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Coffee
import com.composables.icons.lucide.Github
import com.composables.icons.lucide.Heart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Star
import com.rinwave.sakuro.core.designsystem.PanelDivider
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SettingsPanel
import com.rinwave.sakuro.core.ui.AppInfo
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.about_link_issues
import com.rinwave.sakuro.feature.settings.resources.support_coffee
import com.rinwave.sakuro.feature.settings.resources.support_feedback
import com.rinwave.sakuro.feature.settings.resources.support_intro
import com.rinwave.sakuro.feature.settings.resources.support_other
import com.rinwave.sakuro.feature.settings.resources.support_star
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SupportSettingsTab() {
    val uriHandler = LocalUriHandler.current
    Text(
        stringResource(Res.string.support_intro),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        color = SakuroColors.TextPrimary,
    )
    SettingsPanel(
        title = stringResource(Res.string.support_coffee),
        icon = Lucide.Heart,
        accent = SakuroColors.GlowMagenta,
    ) {
        LinkRow(
            icon = Lucide.Coffee,
            title = "Ko-fi",
            subtitle = AppInfo.DONATE_URL,
            onClick = { uriHandler.openUri(AppInfo.DONATE_URL) },
        )
    }
    SettingsPanel(
        title = stringResource(Res.string.support_other),
        icon = Lucide.Github,
        accent = SakuroColors.AccentLavender,
    ) {
        LinkRow(
            icon = Lucide.Star,
            title = stringResource(Res.string.support_star),
            subtitle = "LinDevHard/sakuro",
            onClick = { uriHandler.openUri(AppInfo.GITHUB_URL) },
        )
        PanelDivider()
        LinkRow(
            icon = Lucide.Github,
            title = stringResource(Res.string.about_link_issues),
            subtitle = stringResource(Res.string.support_feedback),
            onClick = { uriHandler.openUri(AppInfo.ISSUES_URL) },
        )
    }
}

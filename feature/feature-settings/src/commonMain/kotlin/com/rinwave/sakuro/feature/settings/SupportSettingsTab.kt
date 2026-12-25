package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composables.icons.lucide.Coffee
import com.composables.icons.lucide.Github
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Star
import com.rinwave.sakuro.core.designsystem.PanelDivider
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SettingsPanel
import com.rinwave.sakuro.core.settings.SupportReminders
import com.rinwave.sakuro.core.ui.AppInfo
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.about_link_donate
import com.rinwave.sakuro.feature.settings.resources.about_link_issues
import com.rinwave.sakuro.feature.settings.resources.support_coffee
import com.rinwave.sakuro.feature.settings.resources.support_feedback
import com.rinwave.sakuro.feature.settings.resources.support_intro
import com.rinwave.sakuro.feature.settings.resources.support_invitation
import com.rinwave.sakuro.feature.settings.resources.support_later
import com.rinwave.sakuro.feature.settings.resources.support_never
import com.rinwave.sakuro.feature.settings.resources.support_other
import com.rinwave.sakuro.feature.settings.resources.support_star
import com.rinwave.sakuro.feature.settings.resources.support_title
import com.rinwave.sakuro.feature.settings.resources.support_translate
import com.rinwave.sakuro.feature.settings.resources.support_translate_desc
import com.rinwave.sakuro.feature.settings.resources.support_voluntary
import org.jetbrains.compose.resources.stringResource

@Composable
public fun SupportInvitation(reminders: SupportReminders, onOpen: () -> Unit) {
    var visible by remember(reminders) { mutableStateOf(false) }
    LaunchedEffect(reminders) { visible = reminders.takeInvitation() }
    if (!visible) return
    Dialog(onDismissRequest = { visible = false }) {
        InvitationCard(
            onOpen = {
                visible = false
                onOpen()
            },
            onLater = { visible = false },
            onDisable = {
                reminders.disable()
                visible = false
            },
        )
    }
}

@Composable
internal fun InvitationCard(onOpen: () -> Unit, onLater: () -> Unit, onDisable: () -> Unit) {
    Surface(
        modifier = Modifier.widthIn(max = 380.dp),
        shape = RoundedCornerShape(28.dp),
        color = SakuroColors.Surface,
        border = BorderStroke(1.dp, SakuroColors.AccentSakura.copy(alpha = 0.24f)),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BlossomMessage(stringResource(Res.string.support_invitation))
            SupportButton(stringResource(Res.string.about_link_donate), onOpen)
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.support_later))
            }
            TextButton(onClick = onDisable) {
                Text(stringResource(Res.string.support_never), color = SakuroColors.TextMuted)
            }
        }
    }
}

@Composable
internal fun SupportSettingsTab(reminders: SupportReminders) {
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(reminders) { reminders.postpone() }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        SupportContent {
            uriHandler.openUri(AppInfo.DONATE_URL)
            reminders.disable()
        }
    }
}

@Composable
internal fun SupportContent(onDonate: () -> Unit) {
    Column(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        SupportHero(onDonate)
        CommunityLinks()
    }
}

@Composable
private fun CommunityLinks() {
    val uriHandler = LocalUriHandler.current
    SettingsPanel(
        title = stringResource(Res.string.support_other),
        icon = Lucide.Github,
        accent = SakuroColors.AccentLavender,
    ) {
        LinkRow(
            icon = Lucide.Star,
            accent = SakuroColors.AccentSakura,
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
        PanelDivider()
        LinkRow(
            icon = Lucide.Languages,
            accent = SakuroColors.AccentLavender,
            title = stringResource(Res.string.support_translate),
            subtitle = stringResource(Res.string.support_translate_desc),
            onClick = { uriHandler.openUri(AppInfo.ISSUES_URL + "/new") },
        )
    }
}

@Composable
private fun SupportHero(onDonate: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.lg, vertical = SakuroSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BlossomMessage(stringResource(Res.string.support_intro))
        Text(
            "— LinDevHard",
            color = SakuroColors.AccentSakura,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(bottom = 20.dp),
        )
        SupportButton(stringResource(Res.string.support_coffee), onDonate, coffee = true)
        Text(
            stringResource(Res.string.support_voluntary),
            modifier = Modifier.padding(top = SakuroSpacing.xs),
            color = SakuroColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BlossomMessage(message: String) {
    SupportBlossom()
    Text(
        stringResource(Res.string.support_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        color = SakuroColors.TextPrimary,
        textAlign = TextAlign.Center,
    )
    Text(
        message,
        modifier = Modifier.padding(vertical = SakuroSpacing.sm),
        style = MaterialTheme.typography.bodyMedium,
        color = SakuroColors.TextPrimary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SupportButton(label: String, onClick: () -> Unit, coffee: Boolean = false) {
    val brush = Brush.horizontalGradient(listOf(SakuroColors.AccentSakura, SakuroColors.AccentLavender))
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.fillMaxWidth().background(brush, ButtonDefaults.shape),
    ) {
        if (coffee) Icon(Lucide.Coffee, contentDescription = null, modifier = Modifier.padding(end = SakuroSpacing.xs))
        Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
    }
}

package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_keyboard_shortcuts
import com.rinwave.sakuro.feature.player.resources.player_shortcut_focus_video
import com.rinwave.sakuro.feature.player.resources.session_close
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerShortcutsDialog(seekStepSec: Int, fullscreenAvailable: Boolean, onDismiss: () -> Unit) {
    val panelFocus = remember { FocusRequester() }
    val dismissLabel = stringResource(Res.string.session_close)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.focusRequester(panelFocus)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = dismissLabel,
                    onClick = onDismiss,
                )
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = SakuroColors.Background.copy(alpha = 0.91f),
            contentColor = SakuroColors.TextPrimary,
            border = BorderStroke(1.dp, SakuroColors.AccentSakura.copy(alpha = 0.28f)),
        ) {
            Column(Modifier.heightIn(max = 580.dp)) {
                Text(
                    stringResource(Res.string.player_keyboard_shortcuts),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)
                        .semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                ShortcutsDivider()
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                ) {
                    ShortcutRows(seekStepSec, fullscreenAvailable)
                }
            }
        }
        LaunchedEffect(panelFocus) { panelFocus.requestFocus() }
    }
}

@Composable
private fun ShortcutRows(seekStepSec: Int, fullscreenAvailable: Boolean) {
    for (shortcut in shortcutHelp(fullscreenAvailable)) {
        val description = if (supportsImmersiveMode) shortcut.immersiveDescription else shortcut.description
        val action = if (shortcut.command == ShortcutCommand.SEEK) {
            stringResource(description, shortcut.seekSeconds(seekStepSec))
        } else {
            stringResource(description)
        }
        val keys = shortcut.keys.map { binding ->
            binding.labelResource?.let { stringResource(it) } ?: binding.label
        }
        val hint = if (shortcut.availability.requiresVideoFocus) {
            stringResource(Res.string.player_shortcut_focus_video)
        } else {
            null
        }
        ShortcutRow(action, keys, hint)
    }
}

@Composable
private fun ShortcutRow(action: String, keys: List<String>, hint: String?) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 39.dp).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(action, style = MaterialTheme.typography.bodyMedium)
            if (hint != null) {
                Text(hint, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (key in keys) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = SakuroColors.SurfaceElevated,
                    contentColor = SakuroColors.TextPrimary,
                    border = BorderStroke(1.dp, SakuroColors.TextMuted.copy(alpha = 0.28f)),
                ) {
                    Box(
                        Modifier.defaultMinSize(minWidth = 30.dp, minHeight = 28.dp).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(key, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutsDivider() {
    HorizontalDivider(color = SakuroColors.TextMuted.copy(alpha = 0.18f))
}

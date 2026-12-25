package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDismissArea
import com.rinwave.sakuro.core.designsystem.SakuroOverlayIcon
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.sakuroOverlay
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_keyboard_shortcuts
import com.rinwave.sakuro.feature.player.resources.player_shortcut_focus_video
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerShortcutsDialog(seekStepSec: Int, fullscreenAvailable: Boolean, onDismiss: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    val shape = MaterialTheme.shapes.extraLarge
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box {
            SakuroDismissArea(onDismiss, Modifier.matchParentSize())
            Surface(
                modifier = Modifier
                    .padding(horizontal = SakuroSpacing.lg, vertical = SakuroSpacing.md)
                    .widthIn(max = 472.dp)
                    .fillMaxWidth()
                    .sakuroOverlay(shape, elevation = 16.dp),
                shape = shape,
                color = Color.Transparent,
                contentColor = SakuroColors.TextPrimary,
            ) {
                Column(Modifier.heightIn(max = 580.dp)) {
                    Row(
                        Modifier.padding(horizontal = SakuroSpacing.lg, vertical = SakuroSpacing.md),
                        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SakuroOverlayIcon(Lucide.Keyboard)
                        Text(
                            stringResource(Res.string.player_keyboard_shortcuts),
                            modifier = Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.focusRequester(closeFocus)) {
                            Icon(
                                Lucide.X,
                                stringResource(SakuroStrings.close),
                                Modifier.size(SakuroSize.toolbarIcon),
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = SakuroSpacing.lg),
                        color = SakuroColors.TextMuted.copy(alpha = 0.18f),
                    )
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                            .padding(
                                start = SakuroSpacing.lg,
                                end = SakuroSpacing.lg,
                                top = SakuroSpacing.xs,
                                bottom = SakuroSpacing.md,
                            ),
                    ) {
                        ShortcutRows(seekStepSec, fullscreenAvailable)
                    }
                }
            }
        }
        LaunchedEffect(closeFocus) { closeFocus.requestFocus() }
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
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 39.dp).padding(vertical = SakuroSpacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(action, style = MaterialTheme.typography.bodyMedium)
            if (hint != null) {
                Text(hint, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs)) {
            for (key in keys) ShortcutKeycap(key)
        }
    }
}

private val KeycapBackground = Brush.verticalGradient(
    listOf(SakuroColors.TextMuted.copy(alpha = 0.17f), SakuroColors.TextMuted.copy(alpha = 0.07f)),
)

@Composable
private fun ShortcutKeycap(label: String) {
    val shape = MaterialTheme.shapes.extraSmall
    Box(
        Modifier.defaultMinSize(minWidth = 32.dp, minHeight = 28.dp)
            .background(KeycapBackground, shape)
            .border(SakuroSize.hairline, SakuroColors.TextMuted.copy(alpha = 0.24f), shape)
            .padding(horizontal = SakuroSpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

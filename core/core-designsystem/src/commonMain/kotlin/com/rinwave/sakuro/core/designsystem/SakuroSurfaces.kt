package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.rinwave.sakuro.core.designsystem.resources.Res
import com.rinwave.sakuro.core.designsystem.resources.designsystem_close
import org.jetbrains.compose.resources.stringResource

@Composable
fun SakuroDialog(
    title: String,
    icon: ImageVector,
    close: () -> Unit,
    compact: Boolean = false,
    /** Off for forms, where a stray tap would throw away what was typed. */
    closeOnOutsideTap: Boolean = true,
    action: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize()
                .then(
                    if (closeOnOutsideTap) {
                        Modifier.clickable(interactionSource = null, indication = null, onClick = close)
                    } else {
                        Modifier
                    },
                )
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(SakuroSpacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().heightIn(max = 620.dp)
                    .then(if (compact) Modifier else Modifier.fillMaxHeight()),
                shape = MaterialTheme.shapes.extraLarge,
                color = SakuroColors.Surface,
                border = BorderStroke(SakuroSize.hairline, Color.White.copy(alpha = 0.1f)),
            ) {
                Column(Modifier.padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.sm)) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = SakuroSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SakuroOverlayIcon(icon, Modifier.padding(end = SakuroSpacing.sm))
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        action()
                        IconButton(onClick = close) {
                            Icon(
                                Lucide.X,
                                stringResource(Res.string.designsystem_close),
                                Modifier.size(SakuroSize.icon),
                            )
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun SakuroCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = SakuroColors.Surface,
        border = BorderStroke(SakuroSize.hairline, Color.White.copy(alpha = 0.07f)),
    ) {
        val gradient = Brush.linearGradient(listOf(SakuroColors.SurfaceElevated, SakuroColors.Surface))
        Column(
            Modifier.fillMaxWidth().background(gradient).padding(SakuroSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
            content = content,
        )
    }
}

@Composable
fun SakuroAction(title: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = SakuroSize.touchTarget),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = SakuroColors.AccentSakura,
            contentColor = SakuroColors.Background,
        ),
    ) { Text(title) }
}

@Composable
fun SakuroAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = SakuroColors.Surface,
        titleContentColor = SakuroColors.TextPrimary,
        textContentColor = SakuroColors.TextMuted,
        title = { ProvideTextStyle(MaterialTheme.typography.titleLarge, title) },
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}

@Composable
fun SakuroNotice(
    icon: ImageVector,
    title: String,
    message: String,
    error: Boolean = false,
    action: @Composable () -> Unit = {},
) {
    SakuroCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            SakuroOverlayIcon(icon, accent = if (error) MaterialTheme.colorScheme.error else SakuroColors.AccentSakura)
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        Text(message, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        action()
    }
}

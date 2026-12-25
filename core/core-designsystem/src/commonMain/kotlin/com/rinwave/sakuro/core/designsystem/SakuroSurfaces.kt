package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (closeOnOutsideTap) SakuroDismissArea(close, Modifier.matchParentSize())
            Surface(
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(SakuroSpacing.sm)
                    .widthIn(max = 680.dp).fillMaxWidth().heightIn(max = 620.dp)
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
                        Text(
                            title,
                            Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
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

/** The one main action of a screen, card or dialog. */
@Composable
fun SakuroAction(
    title: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    /** Off where the button sits in a row or among settings. */
    fillWidth: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.actionSize(fillWidth),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = SakuroColors.AccentSakura,
            contentColor = SakuroColors.Background,
        ),
    ) { ActionLabel(title, icon) }
}

/** An outlined alternative next to a [SakuroAction]. */
@Composable
fun SakuroSecondaryAction(
    title: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    fillWidth: Boolean = true,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.actionSize(fillWidth),
        shape = MaterialTheme.shapes.medium,
    ) { ActionLabel(title, icon) }
}

private fun Modifier.actionSize(fillWidth: Boolean) =
    then(if (fillWidth) Modifier.fillMaxWidth() else Modifier).heightIn(min = SakuroSize.touchTarget)

@Composable
private fun ActionLabel(title: String, icon: ImageVector?) {
    if (icon != null) Icon(icon, null, Modifier.padding(end = SakuroSpacing.xs).size(SakuroSize.icon))
    Text(title)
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
        title = {
            Box(Modifier.semantics(mergeDescendants = true) { heading() }) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
            }
        },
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

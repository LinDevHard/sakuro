package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide

/** A row of a [SettingsPanel] that leads to another screen, or outside with its own [trailingIcon]. */
@Composable
fun SakuroNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accent: Color = SakuroColors.AccentSakura,
    trailingIcon: ImageVector = Lucide.ChevronRight,
) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = SakuroSize.touchTarget)
            .padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
    ) {
        if (icon != null) IconDisc(icon, accent)
        Column(Modifier.weight(1f)) {
            Text(title, color = SakuroColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
            Subtitle(subtitle)
        }
        Trailing(trailingIcon)
    }
}

/** A standalone card that leads to another screen. */
@Composable
fun SakuroNavCard(
    title: String,
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = SakuroColors.AccentSakura,
) {
    Surface(
        color = SakuroColors.Surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(SakuroSize.hairline, SakuroColors.Twilight.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        SakuroNavRow(title, onClick, Modifier.heightIn(min = 76.dp), subtitle, icon, accent)
    }
}

/** A filled button-like row that opens a picker or a dialog from a panel or a form. */
@Composable
fun SakuroPickerRow(
    title: String,
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    color: Color = SakuroColors.SurfaceElevated,
    enabled: Boolean = true,
    details: @Composable ColumnScope.() -> Unit = {},
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = color,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = SakuroSize.touchTarget)
                .padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            Icon(icon, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.AccentSakura)
            Column(Modifier.weight(1f)) {
                Text(title, color = SakuroColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                Subtitle(subtitle)
                details()
            }
            Trailing(Lucide.ChevronRight)
        }
    }
}

/** The tinted disc behind the icon of a settings row or panel title. */
@Composable
internal fun IconDisc(icon: ImageVector, accent: Color) {
    Surface(color = accent.copy(alpha = 0.15f), shape = CircleShape) {
        Icon(icon, null, Modifier.padding(SakuroSpacing.xs).size(SakuroSize.icon), tint = accent)
    }
}

@Composable
private fun Subtitle(text: String?) {
    if (text != null) Text(text, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Trailing(icon: ImageVector) {
    Icon(icon, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.TextMuted)
}

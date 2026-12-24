package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * A titled card that groups related settings. The header shows an accented icon,
 * a title and an optional one-line description; [content] renders the rows.
 */
@Composable
fun SettingsPanel(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = SakuroColors.AccentSakura,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = SakuroColors.Surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(SakuroSize.hairline, SakuroColors.Twilight.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs),
    ) {
        Column(Modifier.padding(vertical = SakuroSpacing.sm)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = accent.copy(alpha = 0.15f), shape = CircleShape) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.padding(SakuroSpacing.xs).size(SakuroSize.icon),
                    )
                }
                Column(Modifier.padding(start = SakuroSpacing.sm)) {
                    Text(
                        title,
                        color = SakuroColors.TextPrimary,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            color = SakuroColors.TextMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            content()
        }
    }
}

/** A hairline divider inset to align with row content. */
@Composable
fun PanelDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xxs)
            .height(1.dp)
            .background(SakuroColors.Twilight.copy(alpha = 0.35f)),
    )
}

/** A switch whose whole row is the touch target. The optional [icon] lights up while it is on. */
@Composable
fun SettingSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    inset: Boolean = false,
    icon: ImageVector? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(
                start = if (inset) SakuroSpacing.xl else SakuroSpacing.md,
                end = SakuroSpacing.md,
                top = SakuroSpacing.sm,
                bottom = SakuroSpacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (checked) SakuroColors.AccentSakura else SakuroColors.TextMuted,
                modifier = Modifier.padding(end = SakuroSpacing.sm).size(SakuroSize.icon),
            )
        }
        Column(Modifier.weight(1f).padding(end = SakuroSpacing.sm)) {
            Text(
                title,
                color = if (enabled) SakuroColors.TextPrimary else SakuroColors.TextMuted,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (subtitle != null) {
                Text(subtitle, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SakuroColors.TextPrimary,
                checkedTrackColor = SakuroColors.GlowMagenta,
                checkedBorderColor = SakuroColors.GlowMagenta,
                uncheckedTrackColor = SakuroColors.SurfaceElevated,
                uncheckedBorderColor = SakuroColors.Twilight,
            ),
        )
    }
}

@Composable
fun SettingSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = if (enabled) SakuroColors.TextPrimary else SakuroColors.TextMuted,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Surface(
                color = SakuroColors.AccentSakura.copy(alpha = if (enabled) 0.16f else 0.06f),
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                Text(
                    valueText,
                    color = if (enabled) SakuroColors.AccentSakura else SakuroColors.TextMuted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xxs),
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = SakuroColors.AccentSakura,
                activeTrackColor = SakuroColors.GlowMagenta,
                inactiveTrackColor = SakuroColors.Twilight.copy(alpha = 0.5f),
            ),
        )
    }
}

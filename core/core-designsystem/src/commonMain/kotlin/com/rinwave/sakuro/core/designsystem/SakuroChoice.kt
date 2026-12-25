package com.rinwave.sakuro.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide

@Composable
private fun Caption(value: String, lines: Int = 1) {
    if (value.isNotBlank()) {
        Text(
            value,
            color = SakuroColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SakuroChoice(
    label: String,
    selected: Boolean,
    subtitle: String? = null,
    badge: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(SakuroMotion.SelectionMillis),
    )
    val accent = SakuroColors.AccentSakura
    val tint = lerp(if (enabled) SakuroColors.TextPrimary else SakuroColors.TextMuted, accent, progress)
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
            .background(accent.copy(alpha = 0.10f * progress))
            .border(SakuroSize.hairline, accent.copy(alpha = 0.18f * progress), shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton) {
                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
    ) {
        Box(
            Modifier.size(SakuroSize.icon)
                .border(SakuroSize.hairline, lerp(SakuroColors.TextMuted, accent, progress), CircleShape)
                .background(accent.copy(alpha = progress), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Lucide.Check,
                null,
                Modifier.size(16.dp).graphicsLayer {
                    alpha = progress
                    scaleX = 0.6f + progress * 0.4f
                    scaleY = scaleX
                },
                tint = SakuroColors.Background,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Caption(subtitle.orEmpty(), lines = 3)
        }
        if (badge != null) {
            Surface(color = Color.White.copy(alpha = 0.06f), shape = MaterialTheme.shapes.extraSmall) {
                Box(Modifier.padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xxs)) { Caption(badge) }
            }
        }
    }
}

@Composable
fun SakuroChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val feedback = LocalHapticFeedback.current
    FilterChip(
        selected = selected,
        onClick = {
            if (!selected) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        label = label,
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = SakuroColors.AccentSakura.copy(alpha = 0.16f),
            selectedLabelColor = SakuroColors.AccentSakura,
            labelColor = SakuroColors.TextMuted,
        ),
    )
}

/** One choice out of a few short options that wrap onto new lines. Nothing is lit when [selected] is not listed. */
@Composable
fun <T> SakuroChipGroup(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FlowRow(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
    ) {
        options.forEach { option ->
            SakuroChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                enabled = enabled,
            )
        }
    }
}

/** A chip with a muted second line, and a [warning] under it when the option may not work. */
@Composable
fun SakuroDetailChip(
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    warning: String? = null,
) {
    SakuroChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        // Too tall for the touch target to add space around it, as it does for one-line chips.
        modifier = modifier.padding(vertical = SakuroSpacing.xxs).heightIn(min = 52.dp),
        label = {
            Column(Modifier.padding(vertical = SakuroSpacing.xs)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                Text(detail, style = MaterialTheme.typography.labelSmall, color = SakuroColors.TextMuted)
                if (warning != null) {
                    Text(warning, style = MaterialTheme.typography.labelSmall, color = SakuroColors.AccentSakura)
                }
            }
        },
    )
}

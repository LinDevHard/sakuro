package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide

/** A label over a group of items, with an optional [trailing] status. */
@Composable
fun SakuroSectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
    ) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = SakuroColors.TextPrimary,
        )
        trailing?.invoke()
    }
}

/** A tiny tag: a protocol, a file format. */
@Composable
fun SakuroBadge(text: String, modifier: Modifier = Modifier, accent: Color = SakuroColors.TextMuted) {
    Text(
        text,
        modifier.background(accent.copy(alpha = 0.14f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = accent,
        maxLines = 1,
    )
}

/**
 * A tappable list item: [leading] artwork, a title with [details] under it and optional
 * [trailing] controls.
 */
@Composable
fun SakuroListTile(
    title: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    titleLines: Int = 2,
    accent: Color = SakuroColors.Twilight,
    trailing: (@Composable () -> Unit)? = null,
    details: @Composable ColumnScope.() -> Unit = {},
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = SakuroColors.Surface,
        border = BorderStroke(SakuroSize.hairline, accent.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.12f), Color.Transparent)))
                .heightIn(min = 72.dp)
                .padding(SakuroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            leading()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = SakuroColors.TextPrimary,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                details()
            }
            trailing?.invoke()
        }
    }
}

/** A rounded square with an accented glyph: the artwork of tiles that have no picture. */
@Composable
fun SakuroGlyph(icon: ImageVector, modifier: Modifier = Modifier, accent: Color = SakuroColors.AccentSakura) {
    Box(
        modifier.size(48.dp)
            .background(
                Brush.linearGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.08f))),
                MaterialTheme.shapes.medium,
            )
            .border(SakuroSize.hairline, accent.copy(alpha = 0.22f), MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(SakuroSize.toolbarIcon))
    }
}

/** Where the user is in a folder tree; every step but the last one leads back. */
@Composable
fun SakuroBreadcrumbs(steps: List<String>, onStep: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    // The current folder is the last step: keep it in view on deep paths.
    LaunchedEffect(steps, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue) }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        steps.forEachIndexed { index, step ->
            val current = index == steps.lastIndex
            if (index > 0) {
                Icon(Lucide.ChevronRight, null, tint = SakuroColors.Twilight, modifier = Modifier.size(16.dp))
            }
            TextButton(onClick = { onStep(index) }, enabled = !current) {
                Text(
                    step,
                    color = if (current) SakuroColors.AccentSakura else SakuroColors.TextMuted,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
            }
        }
    }
}

/**
 * A whole-area message with a glowing glyph: nothing here yet, or something went wrong. In a
 * short window the glyph moves beside the text, which keeps the actions in view.
 */
@Composable
fun SakuroEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    accent: Color = SakuroColors.AccentSakura,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    if (windowHeight < SakuroBreakpoints.compactHeight) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.md, Alignment.CenterHorizontally),
        ) {
            GlowingGlyph(icon, accent)
            Column(Modifier.weight(1f, fill = false)) {
                EmptyStateText(title, message, TextAlign.Start)
                Spacer(Modifier.height(SakuroSpacing.sm))
                EmptyStateActions(Alignment.Start, actions)
            }
        }
    } else {
        Column(
            modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.lg, vertical = SakuroSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlowingGlyph(icon, accent)
            Spacer(Modifier.height(SakuroSpacing.xs))
            EmptyStateText(title, message, TextAlign.Center)
            Spacer(Modifier.height(SakuroSpacing.lg))
            EmptyStateActions(Alignment.CenterHorizontally, actions)
        }
    }
}

@Composable
private fun GlowingGlyph(icon: ImageVector, accent: Color) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(152.dp).background(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent)),
                CircleShape,
            ),
        )
        Box(
            Modifier.size(88.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(SakuroColors.SurfaceElevated, SakuroColors.Surface)))
                .border(
                    SakuroSize.hairline,
                    Brush.linearGradient(listOf(accent, SakuroColors.AccentLavender.copy(alpha = 0.4f))),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(36.dp))
        }
    }
}

@Composable
private fun EmptyStateText(title: String, message: String, align: TextAlign) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        color = SakuroColors.TextPrimary,
        textAlign = align,
    )
    Spacer(Modifier.height(SakuroSpacing.xs))
    Text(
        message,
        Modifier.widthIn(max = 440.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = SakuroColors.TextMuted,
        textAlign = align,
    )
}

@Composable
private fun EmptyStateActions(alignment: Alignment.Horizontal, actions: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = 320.dp),
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
        content = actions,
    )
}

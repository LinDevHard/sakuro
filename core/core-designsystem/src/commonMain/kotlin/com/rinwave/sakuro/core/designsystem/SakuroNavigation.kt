package com.rinwave.sakuro.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One destination of a [SakuroDock] or [SakuroRail]. */
data class SakuroDestination(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

private val DockBorder = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)),
)
private val InlinePadding = 14.dp
private val InlineGap = SakuroSpacing.xs
private val ItemGap = SakuroSpacing.xxs
private val DockPadding = 6.dp

@Composable
private fun labelStyle(): TextStyle = MaterialTheme.typography.labelMedium.copy(
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.2.sp,
)

private fun Modifier.dockSurface(shape: Shape): Modifier =
    background(SakuroColors.SurfaceElevated, shape)
        .border(SakuroSize.hairline, DockBorder, shape)
        .padding(DockPadding)

/** Floating bottom navigation. Labels move under the icons when a row is too narrow for them. */
@Composable
fun SakuroDock(destinations: List<SakuroDestination>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val style = labelStyle()
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val labels = destinations.map { it.label }
        val inlineWidth: Dp = remember(labels, style, density) {
            val text = labels.sumOf { measurer.measure(it, style, maxLines = 1).size.width }
            val perItem = SakuroSize.icon + InlineGap + InlinePadding * 2
            with(density) { text.toDp() } + perItem * labels.size + ItemGap * (labels.size - 1) + DockPadding * 2
        }
        val stacked = inlineWidth > maxWidth
        Row(
            Modifier.dockSurface(if (stacked) MaterialTheme.shapes.extraLarge else CircleShape).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ItemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEach { destination ->
                if (stacked) {
                    StackedItem(destination, style, Modifier.weight(1f))
                } else {
                    InlineItem(destination, style)
                }
            }
        }
    }
}

/** The same destinations as a floating side panel, for wide or short windows. */
@Composable
fun SakuroRail(destinations: List<SakuroDestination>, modifier: Modifier = Modifier) {
    Column(
        modifier.dockSurface(MaterialTheme.shapes.extraLarge).selectableGroup()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(ItemGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val width = with(LocalDensity.current) { (64.sp.toDp()).coerceIn(64.dp, 96.dp) }
        destinations.forEach { StackedItem(it, labelStyle(), Modifier.width(width)) }
    }
}

@Composable
private fun InlineItem(destination: SakuroDestination, style: TextStyle) {
    val tint = destination.tint()
    Row(
        Modifier.destination(destination, CircleShape).heightIn(min = SakuroSize.touchTarget)
            .padding(horizontal = InlinePadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlineGap),
    ) {
        Icon(destination.icon, null, tint = tint, modifier = Modifier.size(SakuroSize.icon))
        Text(destination.label, style = style, color = tint, maxLines = 1)
    }
}

@Composable
private fun StackedItem(destination: SakuroDestination, style: TextStyle, modifier: Modifier) {
    val tint = destination.tint()
    Column(
        modifier.destination(destination, MaterialTheme.shapes.large)
            .widthIn(min = SakuroSize.touchTarget).heightIn(min = 56.dp)
            .padding(horizontal = SakuroSpacing.xxs, vertical = SakuroSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs, Alignment.CenterVertically),
    ) {
        Icon(destination.icon, null, tint = tint, modifier = Modifier.size(SakuroSize.icon))
        Text(destination.label, style = style, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SakuroDestination.tint(): Color = animateColorAsState(
    if (selected) SakuroColors.TextPrimary else SakuroColors.TextMuted,
    tween(SakuroMotion.SelectionMillis),
).value

@Composable
private fun Modifier.destination(destination: SakuroDestination, shape: Shape): Modifier {
    val haptics = LocalHapticFeedback.current
    val background by animateColorAsState(
        SakuroColors.Twilight.copy(alpha = if (destination.selected) 1f else 0f),
        tween(SakuroMotion.SelectionMillis),
    )
    return clip(shape).background(background).selectable(destination.selected, role = Role.Tab) {
        if (!destination.selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        destination.onClick()
    }
}

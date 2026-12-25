package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val OverlayBackground = Brush.horizontalGradient(
    listOf(SakuroColors.SurfaceElevated.copy(alpha = 0.94f), SakuroColors.Background.copy(alpha = 0.88f)),
)

/** Shared translucent surface for overlays displayed above content. */
fun Modifier.sakuroOverlay(
    shape: Shape,
    accent: Color = SakuroColors.AccentSakura,
    elevation: Dp = 10.dp,
): Modifier {
    val border = Brush.verticalGradient(listOf(accent.copy(alpha = 0.40f), Color.White.copy(alpha = 0.07f)))
    return shadow(elevation, shape, clip = false)
        .background(OverlayBackground, shape)
        .border(SakuroSize.hairline, border, shape)
}

@Composable
fun SakuroOverlayIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accent: Color = SakuroColors.AccentSakura,
) {
    val background = Brush.verticalGradient(listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.09f)))
    Box(
        modifier.size(36.dp).background(background, CircleShape)
            .border(SakuroSize.hairline, accent.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(SakuroSize.icon), tint = accent)
    }
}

/** A card over the video or another picture: a notice, a suggestion or, with [onClick], a button. */
@Composable
fun SakuroOverlayCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val color = SakuroColors.SurfaceElevated.copy(alpha = 0.94f)
    val shape = MaterialTheme.shapes.medium
    if (onClick == null) {
        Surface(modifier, shape, color, SakuroColors.TextPrimary, content = content)
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = SakuroColors.TextPrimary,
            content = content,
        )
    }
}

/** A short label that stays readable on any picture: a duration, a state or a side of a comparison. */
@Composable
fun SakuroScrimLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelSmall,
    maxLines: Int = 1,
) {
    Text(
        text,
        modifier.background(Color.Black.copy(alpha = 0.65f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xxs),
        color = SakuroColors.TextPrimary,
        style = style,
        maxLines = maxLines,
    )
}

package com.rinwave.sakuro.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The logo's metallic gradient (docs/product/brand.md §2). */
private val WordmarkGradient = Brush.horizontalGradient(
    listOf(Color(0xFFF6D9E6), Color(0xFFE79ECB), Color(0xFFB98CD9)),
)

private const val MAX_WORDMARK_FONT_SCALE = 1.3f

/** The product name as a logo. It grows less than text does, so the toolbar keeps room for actions. */
@Composable
fun SakuroWordmark(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_WORDMARK_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides capped) {
        Text(
            "SAKURO",
            // Screen readers spell out all caps.
            modifier.semantics {
                contentDescription = "Sakuro"
                heading()
            },
            style = MaterialTheme.typography.titleLarge.copy(
                brush = WordmarkGradient,
                fontSize = 20.sp,
                letterSpacing = 6.sp,
                fontWeight = FontWeight.Normal,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * A soft twilight glow in the upper corner. It paints only the area it lights, over the page
 * background that is already there: a scrolling screen redraws this on every frame.
 */
fun Modifier.sakuroTwilight(): Modifier = drawWithCache {
    val center = Offset(size.width * 0.8f, -48.dp.toPx())
    val radius = maxOf(420.dp.toPx(), size.width * 0.5f)
    val glow = Brush.radialGradient(
        colors = listOf(
            SakuroColors.Twilight.copy(alpha = 0.85f),
            SakuroColors.Twilight.copy(alpha = 0.32f),
            SakuroColors.Twilight.copy(alpha = 0f),
        ),
        center = center,
        radius = radius,
    )
    val left = (center.x - radius).coerceAtLeast(0f)
    val lit = Size(size.width - left, (center.y + radius).coerceAtMost(size.height))
    onDrawBehind { drawRect(glow, Offset(left, 0f), lit) }
}

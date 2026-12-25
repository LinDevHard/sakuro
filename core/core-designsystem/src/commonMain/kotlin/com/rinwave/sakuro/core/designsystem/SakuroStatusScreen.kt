package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/**
 * A full-screen state that replaces the content: a failure or the end of a stream. The [badge]
 * carries a short technical code. Pass [onBack] when none of the [actions] leads back.
 */
@Composable
fun SakuroStatusScreen(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            // Opaque: the content behind it may still show its loader.
            .background(SakuroColors.Background)
            .background(
                Brush.radialGradient(
                    listOf(SakuroColors.Twilight.copy(alpha = 0.55f), SakuroColors.Background),
                    radius = 1400f,
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 440.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                StatusDisc(
                    icon,
                    SakuroColors.AccentSakura,
                    glow = SakuroColors.GlowMagenta.copy(alpha = 0.35f),
                    glowSize = 176.dp,
                    size = 112.dp,
                    iconSize = 48.dp,
                )
                if (badge != null) StatusBadge(badge, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
            }
            Spacer(Modifier.height(28.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = SakuroColors.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = SakuroColors.TextMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            actions()
        }
        if (onBack != null) {
            TextButton(onBack, Modifier.align(Alignment.TopStart).padding(SakuroSpacing.xxs)) {
                Icon(Lucide.ArrowLeft, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.TextPrimary)
                Text(
                    stringResource(SakuroStrings.back),
                    Modifier.padding(start = SakuroSpacing.xs),
                    color = SakuroColors.TextPrimary,
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, modifier: Modifier) {
    Text(
        text,
        modifier
            .background(SakuroColors.Background, CircleShape)
            .border(SakuroSize.hairline, SakuroColors.AccentSakura.copy(alpha = 0.7f), CircleShape)
            .padding(horizontal = SakuroSpacing.sm, vertical = SakuroSpacing.xxs),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = SakuroColors.TextPrimary,
    )
}

/** The glowing disc behind the icon of an empty or failed state. */
@Composable
internal fun StatusDisc(icon: ImageVector, accent: Color, glow: Color, glowSize: Dp, size: Dp, iconSize: Dp) {
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(glowSize).background(Brush.radialGradient(listOf(glow, Color.Transparent)), CircleShape))
        Box(
            Modifier.size(size)
                .background(
                    Brush.linearGradient(listOf(SakuroColors.SurfaceElevated, SakuroColors.Surface)),
                    CircleShape,
                )
                .border(
                    SakuroSize.hairline,
                    Brush.linearGradient(listOf(accent, SakuroColors.AccentLavender.copy(alpha = 0.6f))),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(iconSize), tint = accent)
        }
    }
}

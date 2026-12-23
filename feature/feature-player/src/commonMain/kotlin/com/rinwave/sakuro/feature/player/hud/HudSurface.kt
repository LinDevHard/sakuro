package com.rinwave.sakuro.feature.player.hud

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.sakuroOverlay

/** Height of a one-line pill and width of a side rail; half of it is the shared corner radius. */
internal val HudThickness = 44.dp
private val HudRadius = HudThickness / 2

/** Gap between the edge of a HUD card and the picture inside it. */
internal val HudInset = 6.dp
internal val HudInnerShape = RoundedCornerShape(HudRadius - HudInset)
private val HudShape = RoundedCornerShape(HudRadius)

/** Room for the shadow: a fading layer clips everything outside its bounds. */
internal val HudShadowRoom = 12.dp

private const val HUD_ENTER_SCALE = 0.92f
private const val HUD_EXIT_SCALE = 0.96f
private const val HUD_CHEVRONS = 2
private const val CHEVRON_IDLE_ALPHA = 0.35f

internal fun <T> hudSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 500f)

/** Shows [state] with the shared HUD motion. A new [contentKey] cross-fades, the same key updates in place. */
@Composable
internal fun <T : Any> HudSlot(
    state: T?,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    contentKey: (T) -> Any = { it::class },
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        contentAlignment = contentAlignment,
        transitionSpec = {
            val enter = fadeIn(tween(SakuroMotion.HudEnterMillis)) + scaleIn(hudSpring(), HUD_ENTER_SCALE)
            val exit = fadeOut(tween(SakuroMotion.HudExitMillis)) +
                scaleOut(tween(SakuroMotion.HudExitMillis), HUD_EXIT_SCALE)
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        contentKey = { current -> current?.let(contentKey) },
        label = "hud",
    ) { current ->
        if (current != null) Box(Modifier.padding(HudShadowRoom)) { content(current) }
    }
}

/** The one surface of every player HUD: shape, translucency, text style and resize motion. */
@Composable
internal fun HudSurface(
    modifier: Modifier = Modifier,
    accent: Color = SakuroColors.AccentSakura,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val action = if (onClick == null) {
        Modifier
    } else {
        Modifier.clip(HudShape).clickable(role = Role.Button, onClick = onClick)
    }
    val textStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )
    CompositionLocalProvider(
        LocalContentColor provides SakuroColors.TextPrimary,
        LocalTextStyle provides textStyle,
    ) {
        Box(
            modifier
                .then(if (onClick == null) Modifier else Modifier.minimumInteractiveComponentSize())
                .sakuroOverlay(HudShape, accent)
                .then(action)
                .animateContentSize(hudSpring())
                .defaultMinSize(HudThickness, HudThickness),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** One-line pill: an icon or glyph followed by a value. */
@Composable
internal fun HudPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    HudSurface(modifier, onClick = onClick) {
        Row(
            Modifier.padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

@Composable
internal fun HudIcon(icon: ImageVector, tint: Color = SakuroColors.AccentSakura) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(SakuroSize.icon), tint = tint)
}

/** Running » (or «) marks shared by the speed boost and the double-tap seek. */
@Composable
internal fun HudChevrons(forward: Boolean = true) {
    val phase by rememberInfiniteTransition(label = "hudChevrons").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SakuroMotion.PulseMillis, easing = LinearEasing)),
        label = "hudChevronPhase",
    )
    Row(
        Modifier.graphicsLayer { rotationZ = if (forward) 0f else 180f },
        horizontalArrangement = Arrangement.spacedBy((-12).dp),
    ) {
        repeat(HUD_CHEVRONS) { index ->
            Icon(
                Lucide.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(SakuroSize.icon)
                    .graphicsLayer { alpha = chevronAlpha(phase, index, HUD_CHEVRONS) },
                tint = SakuroColors.AccentSakura,
            )
        }
    }
}

/** A smooth wave travelling along the chevrons; seamless when [phase] wraps from 1 to 0. */
internal fun chevronAlpha(phase: Float, index: Int, count: Int): Float {
    val shifted = (phase - index.toFloat() / count + 1f) % 1f
    val wave = 1f - kotlin.math.abs(2f * shifted - 1f)
    return CHEVRON_IDLE_ALPHA + (1f - CHEVRON_IDLE_ALPHA) * wave
}

/** Lucide lock whose shackle is raised by [openness] (1 is open, 0 is closed). */
@Composable
internal fun HudLock(openness: () -> Float) {
    Canvas(Modifier.size(SakuroSize.icon)) {
        val unit = size.width / 24f
        val stroke = Stroke(width = 2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val lift = openness().coerceIn(0f, 1f) * 4f * unit
        drawRoundRect(
            color = SakuroColors.AccentSakura,
            topLeft = Offset(3f * unit, 11f * unit),
            size = Size(18f * unit, 11f * unit),
            cornerRadius = CornerRadius(2f * unit),
            style = stroke,
        )
        // The left leg stays in the body while the right one comes out.
        val shackle = Path().apply {
            moveTo(7f * unit, 11f * unit)
            lineTo(7f * unit, 7f * unit - lift)
            arcTo(
                Rect(7f * unit, 2f * unit - lift, 17f * unit, 12f * unit - lift),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            lineTo(17f * unit, 11f * unit - lift)
        }
        drawPath(shackle, SakuroColors.AccentSakura, style = stroke)
    }
}

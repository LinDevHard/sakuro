package com.rinwave.sakuro.feature.player.controls

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.feature.player.DOUBLE_TAP_LINGER_MS
import com.rinwave.sakuro.feature.player.hud.HudChevrons
import com.rinwave.sakuro.feature.player.hud.HudPill
import com.rinwave.sakuro.feature.player.hud.hudSpring
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.seek_seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * A ripple overlay for double-tap seek: a circle radiates from
 * the tap point, and a HUD capsule shows the direction and the seconds. [rippleKey] restarts the ripple on every tap;
 * [verticalFraction] (0..1) is the vertical position of the tap.
 */
@Composable
internal fun DoubleTapSeekOverlay(
    forward: Boolean,
    seconds: Int,
    rippleKey: Int,
    verticalFraction: Float,
    modifier: Modifier = Modifier,
) {
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(rippleKey) {
        opacity.snapTo(1f)
        delay(DOUBLE_TAP_LINGER_MS - 180L)
        opacity.animateTo(0f, tween(180))
    }
    val ripple = remember { Animatable(0f) }
    LaunchedEffect(rippleKey) {
        ripple.snapTo(0f)
        ripple.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    val capsuleScale = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) { capsuleScale.animateTo(1f, hudSpring()) }

    val lens = remember(forward) { edgeLensShape(forward) }
    Box(
        modifier = modifier.fillMaxHeight().graphicsLayer { alpha = opacity.value }.clip(lens),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().background(SakuroColors.Background.copy(alpha = 0.20f)))

        Canvas(Modifier.matchParentSize()) {
            val cx = if (forward) size.width * 0.72f else size.width * 0.28f
            val cy = (size.height * verticalFraction)
                .coerceIn(size.height * 0.15f, size.height * 0.85f)
            drawCircle(
                color = SakuroColors.TextPrimary.copy(alpha = (1f - ripple.value) * 0.22f),
                radius = size.height * 0.55f * ripple.value,
                center = Offset(cx, cy),
            )
        }

        HudPill(
            Modifier.offset(x = if (forward) 16.dp else (-16).dp).graphicsLayer {
                scaleX = capsuleScale.value
                scaleY = capsuleScale.value
            },
        ) {
            if (!forward) HudChevrons(forward = false)
            AnimatedContent(
                targetState = seconds,
                transitionSpec = {
                    (fadeIn(tween(140)) + slideInVertically(tween(160)) { it / 2 })
                        .togetherWith(fadeOut(tween(100)) + slideOutVertically(tween(120)) { -it / 2 })
                },
                label = "seekSeconds",
            ) { value -> Text(stringResource(Res.string.seek_seconds, value), maxLines = 1) }
            if (forward) HudChevrons()
        }
    }
}

/** Edge lens: a semicircular region at the screen edge, cut out by a quadratic curve. */
private fun edgeLensShape(forward: Boolean) = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    if (forward) {
        moveTo(w, 0f)
        lineTo(w, h)
        quadraticTo(-w * 0.5f, h / 2f, w, 0f)
    } else {
        moveTo(0f, 0f)
        lineTo(0f, h)
        quadraticTo(w * 1.5f, h / 2f, 0f, 0f)
    }
    close()
}

package com.rinwave.sakuro.feature.player.controls

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_pause
import com.rinwave.sakuro.feature.player.resources.player_play
import org.jetbrains.compose.resources.stringResource

/** Dark enough to keep a white icon at 3:1 over a white frame, also with scene colors on. */
private const val TRANSPORT_ALPHA = 0.66f

/** The two halves of the play triangle separate into pause bars without changing the hit area. */
@Composable
internal fun PlayPauseButton(
    ambient: State<Color>,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
        label = "pressScale",
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = ambient.value.copy(alpha = TRANSPORT_ALPHA),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.42f)),
        contentColor = Color.White,
        interactionSource = interaction,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        val progress by animateFloatAsState(if (isPlaying) 1f else 0f, tween(210), label = "playPause")
        val label = stringResource(if (isPlaying) Res.string.player_pause else Res.string.player_play)
        val path = remember { Path() }
        Canvas(
            Modifier.size(72.dp).semantics {
                contentDescription = label
                role = Role.Button
            },
        ) {
            val t = progress
            val unit = size.minDimension / 72f
            fun bar(left: Float, right: Float, leftHeight: Float, rightHeight: Float) {
                path.reset()
                path.moveTo(center.x + left * unit, center.y - leftHeight * unit)
                path.lineTo(center.x + right * unit, center.y - rightHeight * unit)
                path.lineTo(center.x + right * unit, center.y + rightHeight * unit)
                path.lineTo(center.x + left * unit, center.y + leftHeight * unit)
                path.close()
                drawPath(path, Color.White)
                drawPath(path, Color.White, style = Stroke(2f * unit, join = StrokeJoin.Round))
            }
            bar(-9f, 2f - 5f * t, 13f - 2f * t, 6.5f + 4.5f * t)
            bar(2f + t, 13f - 4f * t, 6.5f + 4.5f * t, 11f * t)
        }
    }
}

/** Round skip ± button with the same spring press animation. */
@Composable
internal fun SkipButton(
    ambient: State<Color>,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
        label = "skipScale",
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = ambient.value.copy(alpha = TRANSPORT_ALPHA),
        contentColor = Color.White.copy(alpha = if (enabled) 0.88f else 0.36f),
        interactionSource = interaction,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Icon(icon, contentDescription, Modifier.padding(14.dp).size(20.dp))
    }
}

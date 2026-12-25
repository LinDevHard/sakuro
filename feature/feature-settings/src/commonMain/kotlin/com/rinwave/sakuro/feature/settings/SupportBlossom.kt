package com.rinwave.sakuro.feature.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors

@Composable
internal fun SupportBlossom() {
    val animation = rememberInfiniteTransition(label = "Sakura")
    val glow by animation.animateFloat(
        0.26f, 0.48f,
        infiniteRepeatable(tween(3500), RepeatMode.Reverse),
        label = "Glow",
    )
    val drift by animation.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "Petals",
    )
    val petal = remember {
        Path().apply {
            moveTo(0f, -4f)
            cubicTo(-12f, -10f, -29f, -29f, -8f, -45f)
            lineTo(0f, -39f)
            lineTo(8f, -45f)
            cubicTo(29f, -29f, 12f, -10f, 0f, -4f)
            close()
        }
    }
    val pink = remember {
        Brush.linearGradient(
            listOf(Color(0xFFFFE2EF), Color(0xFFFF92C4), Color(0xFFC64592)),
            Offset(-12f, -44f), Offset(5f, 0f),
        )
    }
    Canvas(Modifier.fillMaxWidth().height(116.dp)) {
        translate(center.x, center.y) {
            scale(size.height / 116f, pivot = Offset.Zero) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(SakuroColors.GlowMagenta.copy(alpha = glow), Color.Transparent),
                        Offset.Zero, 80f,
                    ),
                    80f, Offset.Zero,
                )
                drawFallingPetals(petal, pink, drift)
                repeat(5) { index ->
                    rotate(index * 72f + 12f, Offset.Zero) { drawPath(petal, pink) }
                }
                drawCircle(Color(0xFFFFDEAA), 4f, Offset.Zero)
                repeat(10) { index ->
                    rotate(index * 36f, Offset.Zero) {
                        val tip = Offset(0f, if (index % 2 == 0) -14f else -10f)
                        drawLine(Color(0xFFFFE1C9), Offset.Zero, tip, 0.9f)
                        drawCircle(Color(0xFFFFF1CE), 1.6f, tip)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawFallingPetals(petal: Path, pink: Brush, drift: Float) {
    repeat(6) { index ->
        val t = (drift + index * 0.37f) % 1f
        val side = if (index % 2 == 0) 1 else -1
        val x = side * (62f + index / 2 * 28f + t * 16f)
        translate(x, t * 100f - 50f) {
            rotate(side * (65f + t * 150f), Offset.Zero) {
                scale(0.23f + index % 3 * 0.07f, pivot = Offset.Zero) {
                    drawPath(petal, pink, alpha = 3f * t * (1f - t))
                }
            }
        }
    }
}

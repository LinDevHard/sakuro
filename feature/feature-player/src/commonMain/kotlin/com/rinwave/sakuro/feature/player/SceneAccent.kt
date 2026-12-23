package com.rinwave.sakuro.feature.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val SAMPLE_INTERVAL_MS = 2500L
private const val FADE_MS = 950
private const val SETTLE_MS = 180L

/** Keep text contrast by limiting the added light, even for a fully saturated frame. */
internal fun sceneTint(pixels: IntArray): Color {
    val base = SakuroColors.Background
    var red = 0
    var green = 0
    var blue = 0
    var count = 0
    for (pixel in pixels) {
        val r = pixel ushr 16 and 255
        val g = pixel ushr 8 and 255
        val b = pixel and 255
        val low = minOf(r, g, b)
        val high = maxOf(r, g, b)
        if (pixel ushr 24 < 128 || high < 48 || high - low < 22) continue
        // Subtract the neutral component. Saturated colors contribute more than near-grays.
        red += r - low
        green += g - low
        blue += b - low
        count++
    }
    // A small logo or an isolated subtitle must not color an otherwise neutral scene.
    if (count == 0 || count * 10 < pixels.size) return base
    val floor = minOf(red, green, blue)
    val chroma = maxOf(red, green, blue) - floor
    if (chroma < count * 16) return base
    val strength = (chroma / (count * 100f)).coerceAtMost(1f) * (count * 3f / pixels.size).coerceAtMost(1f)
    val scale = strength * 0.29f / chroma
    return Color(
        base.red + (red - floor) * scale,
        base.green + (green - floor) * scale,
        base.blue + (blue - floor) * scale,
    )
}

internal fun Color.closeTo(other: Color): Boolean =
    maxOf(abs(red - other.red), abs(green - other.green), abs(blue - other.blue)) < 0.035f

@Composable
internal fun rememberSceneTint(
    sample: (suspend () -> IntArray?)?,
    visible: Boolean,
    state: PlayerState,
): State<Color> {
    val ready = state.status == PlaybackStatus.READY && !state.liveEnded
    val pausedAt = if (state.isPlaying) null else state.positionMs
    val base = SakuroColors.Background
    var target by remember(sample) { mutableStateOf(base) }
    if (sample != null && visible && ready) {
        LaunchedEffect(sample, pausedAt) {
            // Debounce seeking and allow the first frame to reach the surface.
            delay(SETTLE_MS)
            do {
                val pixels = sample()
                val next = if (pixels == null) base else withContext(Dispatchers.Default) { sceneTint(pixels) }
                if (!target.closeTo(next)) target = next
                if (pausedAt != null) break
                delay(SAMPLE_INTERVAL_MS)
            } while (true)
        }
    }
    return animateColorAsState(target, tween(FADE_MS))
}

@Composable
internal fun BoxScope.EdgeGradients(ambient: State<Color>) {
    val tint by ambient
    // Gradient scrims keep the frame center bright.
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0f to tint.copy(alpha = 0.72f),
                    0.42f to tint.copy(alpha = 0.34f),
                    1f to Color.Transparent,
                ),
            ),
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .align(Alignment.BottomCenter)
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.58f to tint.copy(alpha = 0.38f),
                    1f to tint.copy(alpha = 0.78f),
                ),
            ),
    )
}

/** Shift the dark panel toward the sample without lifting its brightness on pale footage. */
internal fun ambientSurface(surface: Color, tint: Color, strength: Float): Color {
    val base = SakuroColors.Background
    if (tint == base) return surface
    return Color(
        red = (surface.red + (tint.red - base.red) * strength).coerceIn(0f, 1f),
        green = (surface.green + (tint.green - base.green) * strength).coerceIn(0f, 1f),
        blue = (surface.blue + (tint.blue - base.blue) * strength).coerceIn(0f, 1f),
        alpha = surface.alpha,
    )
}

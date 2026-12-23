package com.rinwave.sakuro.feature.player.controls

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.player.SkipSegment

/**
 * A custom seek bar: draggable, scrubbable and tap-to-seek, with the thumb
 * growing on drag and a gradient fill (glowMagenta → accentSakura).
 * Custom instead of the Material3 Slider API. Scrubbing is reported live;
 * the final position is committed via [onSeek]. Chapter boundaries show as gaps.
 */
@Composable
internal fun SakuroSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrub: ((Long) -> Unit)? = null,
    onScrubbingChanged: ((Boolean) -> Unit)? = null,
    /** Chapter starts; each one after the first cuts a small gap into the track. */
    chapterStartsMs: List<Long> = emptyList(),
    segments: List<SkipSegment> = emptyList(),
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var trackWidth by remember { mutableIntStateOf(0) }
    val dragging = dragFraction != null
    val haptics = LocalHapticFeedback.current
    val chapters by rememberUpdatedState(chapterStartsMs)
    val notify by rememberUpdatedState(onScrubbingChanged)
    val scrub by rememberUpdatedState(onScrub)
    val seek by rememberUpdatedState(onSeek)
    DisposableEffect(durationMs, trackWidth) {
        onDispose {
            if (dragFraction != null) {
                dragFraction = null
                notify?.invoke(false)
            }
        }
    }

    val playedFraction = dragFraction
        ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (durationMs > 0) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 6.dp else 3.dp,
        animationSpec = spring(),
        label = "trackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) 9.dp else 5.dp,
        animationSpec = spring(),
        label = "thumbRadius",
    )

    Box(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .onSizeChanged { trackWidth = it.width }
            .pointerInput(durationMs, trackWidth) {
                if (durationMs <= 0) return@pointerInput
                val inset = 9.dp.toPx()
                var lastX = 0f
                var originY = 0f
                var chapter = -1
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        lastX = offset.x
                        originY = offset.y
                        val fraction = timelineFraction(lastX, size.width, inset)
                        dragFraction = fraction
                        val position = (fraction * durationMs).toLong()
                        chapter = chapters.indexOfLast { it <= position }
                        notify?.invoke(true)
                        scrub?.invoke(position)
                    },
                    onHorizontalDrag = { change, _ ->
                        val delta = (change.position.x - lastX) / usableWidth(size.width, inset)
                        lastX = change.position.x
                        val lift = (originY - change.position.y) / density
                        val fraction = scrubFraction(dragFraction ?: 0f, delta, lift)
                        dragFraction = fraction
                        val position = (fraction * durationMs).toLong()
                        val next = chapters.indexOfLast { it <= position }
                        if (chapter != next) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        chapter = next
                        scrub?.invoke(position)
                    },
                    onDragEnd = {
                        dragFraction?.let { seek((it * durationMs).toLong()) }
                        dragFraction = null
                        notify?.invoke(false)
                    },
                    onDragCancel = {
                        dragFraction = null
                        notify?.invoke(false)
                    },
                )
            }
            .pointerInput(durationMs, trackWidth) {
                if (durationMs <= 0) return@pointerInput
                detectTapGestures { offset ->
                    val inset = 9.dp.toPx()
                    val f = timelineFraction(offset.x, size.width, inset)
                    seek((f * durationMs).toLong())
                }
            },
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .align(Alignment.Center)
                // Offscreen so the chapter gaps clear only the bar, not the video under it.
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            val cy = size.height / 2f
            val h = trackHeight.toPx()
            val start = 9.dp.toPx()
            val end = size.width - start
            val usable = (end - start).coerceAtLeast(0f)

            // Background track.
            drawLine(
                color = SakuroColors.TextPrimary.copy(alpha = 0.23f),
                start = Offset(start, cy),
                end = Offset(end, cy),
                strokeWidth = h,
                cap = StrokeCap.Round,
            )
            // Buffer.
            if (bufferedFraction > 0f) {
                drawLine(
                    color = SakuroColors.TextMuted.copy(alpha = 0.40f),
                    start = Offset(start, cy),
                    end = Offset(start + usable * bufferedFraction, cy),
                    strokeWidth = h,
                    cap = StrokeCap.Round,
                )
            }
            if (durationMs > 0) {
                segments.forEach { segment ->
                    drawLine(
                        color = SakuroColors.AccentLavender.copy(alpha = 0.85f),
                        start = Offset(start + usable * (segment.startMs.toFloat() / durationMs), cy),
                        end = Offset(start + usable * (segment.endMs.toFloat() / durationMs), cy),
                        strokeWidth = h,
                    )
                }
            }
            // Played portion with the gradient.
            val playedX = start + usable * playedFraction
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(SakuroColors.GlowMagenta, SakuroColors.AccentSakura),
                    startX = start,
                    endX = end,
                ),
                start = Offset(start, cy),
                end = Offset(playedX, cy),
                strokeWidth = h,
                cap = StrokeCap.Round,
            )
            // Chapter boundaries: gaps cut through every layer, like a segmented progress bar.
            if (durationMs > 0) {
                val gap = CHAPTER_GAP_DP.dp.toPx()
                chapterStartsMs.forEach { startMs ->
                    if (startMs <= 0 || startMs >= durationMs) return@forEach
                    val x = start + usable * (startMs.toFloat() / durationMs)
                    drawLine(
                        color = SakuroColors.Background,
                        start = Offset(x, cy - h),
                        end = Offset(x, cy + h),
                        strokeWidth = gap,
                        blendMode = BlendMode.Clear,
                    )
                }
            }
            // Thumb: halo + core.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(SakuroColors.AccentSakura.copy(alpha = 0.5f), Color.Transparent),
                    center = Offset(playedX, cy),
                    radius = thumbRadius.toPx() * 2.2f,
                ),
                radius = thumbRadius.toPx() * 2.2f,
                center = Offset(playedX, cy),
            )
            drawCircle(
                color = SakuroColors.AccentSakura,
                radius = thumbRadius.toPx(),
                center = Offset(playedX, cy),
            )
        }
    }
}

private const val CHAPTER_GAP_DP = 2f

internal fun scrubFraction(current: Float, delta: Float, liftDp: Float): Float {
    val precision = ((liftDp - 32f) / 96f).coerceIn(0f, 1f)
    return (current + delta * (1f - precision * 0.9f)).coerceIn(0f, 1f)
}

private fun usableWidth(width: Int, inset: Float): Float = (width - 2 * inset).coerceAtLeast(1f)

internal fun timelineFraction(x: Float, width: Int, inset: Float): Float =
    ((x - inset) / usableWidth(width, inset)).coerceIn(0f, 1f)

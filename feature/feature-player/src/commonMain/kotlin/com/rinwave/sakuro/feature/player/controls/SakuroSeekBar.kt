package com.rinwave.sakuro.feature.player.controls

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.SkipSegment
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_timeline
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The position that screen readers get. TalkBack speaks every change of a focused slider, so passing
 * each playback tick makes it talk over the video. The value follows jumps and pauses at once and
 * running playback every [REPORT_INTERVAL_MS].
 */
@Composable
private fun rememberReportedPosition(positionMs: Long, durationMs: Long): MutableLongState {
    val current by rememberUpdatedState(positionMs)
    val reported = remember(durationMs) { mutableLongStateOf(positionMs) }
    LaunchedEffect(reported) {
        while (true) {
            delay(REPORT_INTERVAL_MS)
            reported.longValue = current
        }
    }
    LaunchedEffect(reported) {
        var previous = current
        snapshotFlow { current }.collectLatest { position ->
            if (abs(position - previous) > JUMP_MS) reported.longValue = position
            previous = position
            delay(PAUSE_MS)
            reported.longValue = position
        }
    }
    return reported
}

private const val REPORT_INTERVAL_MS = 30_000L

/** More than playback covers between two ticks, less than a seek step. */
private const val JUMP_MS = 4_000L

/** Playback reports its position more often than this, so a longer silence means a pause. */
private const val PAUSE_MS = 1_500L

/** One and a half accessibility steps. */
private const val MAX_STEP_FRACTION = 0.015f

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
    /** How far an arrow key moves while the bar has focus. */
    keyStepMs: Long,
    modifier: Modifier = Modifier,
    onScrub: ((Long) -> Unit)? = null,
    onScrubbingChanged: ((Boolean) -> Unit)? = null,
    /** Chapter starts; each one after the first cuts a small gap into the track. */
    chapterStartsMs: List<Long> = emptyList(),
    segments: List<SkipSegment> = emptyList(),
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var trackWidth by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }
    val enlarged = dragFraction != null || focused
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
        targetValue = if (enlarged) 6.dp else 3.dp,
        animationSpec = spring(),
        label = "trackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (enlarged) 9.dp else 5.dp,
        animationSpec = spring(),
        label = "thumbRadius",
    )

    // Without a state text TalkBack reads the raw fraction. The state is a percentage, or the time
    // right after a seek.
    val reported = rememberReportedPosition(positionMs, durationMs)
    val reportedMs = reported.longValue
    var soughtMs by remember { mutableStateOf<Long?>(null) }
    val percent = percentOf(reportedMs, durationMs)
    val stateText = soughtMs?.takeIf { percentOf(it, durationMs) == percent }?.let(::formatTime) ?: "$percent%"
    val seekTo = { target: Long ->
        val position = target.coerceIn(0L, durationMs)
        soughtMs = position
        reported.longValue = position
        seek(position)
    }
    val description = stringResource(Res.string.player_timeline, formatTime(reportedMs), formatTime(durationMs))

    Box(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = description
                stateDescription = stateText
                if (durationMs > 0) {
                    val reportedFraction = (reportedMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    progressBarRangeInfo = ProgressBarRangeInfo(reportedFraction, 0f..1f, ACCESSIBILITY_STEPS)
                    setProgress { fraction ->
                        // A single step counts from the real position, which playback has moved on.
                        val step = fraction - reportedFraction
                        val from = if (abs(step) < MAX_STEP_FRACTION) positionMs else reportedMs
                        seekTo(from + (step * durationMs).roundToLong())
                        true
                    }
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) seekTo(positionMs + direction * keyStepMs)
                true
            }
            .focusable(enabled = durationMs > 0)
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

/** Screen readers move by one step per swipe: 99 inner steps make it 1 % of the video. */
private const val ACCESSIBILITY_STEPS = 99

private fun percentOf(positionMs: Long, durationMs: Long): Long =
    if (durationMs > 0) (positionMs * 100 / durationMs).coerceIn(0, 100) else 0

internal fun scrubFraction(current: Float, delta: Float, liftDp: Float): Float {
    val precision = ((liftDp - 32f) / 96f).coerceIn(0f, 1f)
    return (current + delta * (1f - precision * 0.9f)).coerceIn(0f, 1f)
}

private fun usableWidth(width: Int, inset: Float): Float = (width - 2 * inset).coerceAtLeast(1f)

internal fun timelineFraction(x: Float, width: Int, inset: Float): Float =
    ((x - inset) / usableWidth(width, inset)).coerceIn(0f, 1f)

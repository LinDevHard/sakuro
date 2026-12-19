package com.rinwave.sakuro.feature.player.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronsLeftRight
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.model.ScaleMode
import com.rinwave.sakuro.feature.player.gestures.VideoZoom
import kotlin.math.roundToInt

/** Where the video frame sits in the player, in container pixels (may extend past it when zoomed). */
internal data class FrameRect(val left: Float, val top: Float, val width: Float, val height: Float) {

    /** The frame-width fraction under container x, clamped to the frame. */
    fun fractionAt(x: Float): Float = if (width <= 0f) 0f else ((x - left) / width).coerceIn(0f, 1f)

    /** Container x of a frame-width fraction. */
    fun xAt(fraction: Float): Float = left + fraction * width
}

/**
 * The displayed frame for a [mode] crop plus the [manualZoom] layer scale around the center
 * (as `VideoSurface` + `graphicsLayer` lay it out). Unknown sizes fall back to the container.
 */
@Suppress("LongParameterList") // plain geometry inputs
internal fun displayedFrameRect(
    containerWidth: Float,
    containerHeight: Float,
    videoWidth: Int,
    videoHeight: Int,
    mode: ScaleMode,
    manualZoom: Float,
): FrameRect {
    val sizesKnown = containerWidth > 0f && containerHeight > 0f && minOf(videoWidth, videoHeight) > 0
    if (!sizesKnown) {
        return FrameRect(0f, 0f, containerWidth, containerHeight)
    }
    val videoAspect = videoWidth.toFloat() / videoHeight
    val wider = videoAspect > containerWidth / containerHeight
    val (baseWidth, baseHeight) = when (mode) {
        ScaleMode.FIT -> if (wider) {
            containerWidth to containerWidth / videoAspect
        } else {
            containerHeight * videoAspect to containerHeight
        }
        ScaleMode.ZOOM -> if (wider) {
            containerHeight * videoAspect to containerHeight
        } else {
            containerWidth to containerWidth / videoAspect
        }
        ScaleMode.FILL -> containerWidth to containerHeight
    }
    val width = baseWidth * manualZoom
    val height = baseHeight * manualZoom
    return FrameRect((containerWidth - width) / 2f, (containerHeight - height) / 2f, width, height)
}

private val DRAG_STRIP_WIDTH = 56.dp
private val HANDLE_SIZE = 40.dp
private val LINE_WIDTH = 2.dp
private val LABEL_TOP_MIN = 72.dp

/** Labels move out of the way when the divider gets this close to their side. */
private const val LABEL_HIDE_FRACTION = 0.14f

/** The handle sits above the center transport controls. */
private const val HANDLE_HEIGHT_FRACTION = 0.3f

/**
 * The draggable before/after divider over the video: the original left of [split], the
 * processed frame right of it. Dragging anywhere along the line moves it; a tap on the line
 * behaves like a tap on the video ([onTap]).
 */
@Composable
@Suppress("LongMethod") // one overlay: line, handle, labels and the drag strip
internal fun UpscaleCompareOverlay(
    split: Float,
    videoWidth: Int,
    videoHeight: Int,
    zoom: VideoZoom,
    originalLabel: String,
    processedLabel: String,
    onSplitChange: (Float) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val containerWidth = constraints.maxWidth.toFloat()
        val containerHeight = constraints.maxHeight.toFloat()
        val base =
            displayedFrameRect(containerWidth, containerHeight, videoWidth, videoHeight, ScaleMode.FIT, zoom.scale)
        val frame = base.copy(left = base.left + zoom.offset.x, top = base.top + zoom.offset.y)
        val visibleTop = frame.top.coerceAtLeast(0f)
        val visibleBottom = (frame.top + frame.height).coerceAtMost(containerHeight)
        val lineX = frame.xAt(split).coerceIn(0f, containerWidth)
        val currentFrame by rememberUpdatedState(frame)
        val currentSplit by rememberUpdatedState(split)
        val currentOnSplitChange by rememberUpdatedState(onSplitChange)
        val currentOnTap by rememberUpdatedState(onTap)

        val lineWidthPx = with(density) { LINE_WIDTH.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            drawLine(
                color = Color.Black.copy(alpha = 0.35f),
                start = Offset(lineX, visibleTop),
                end = Offset(lineX, visibleBottom),
                strokeWidth = lineWidthPx * 2.5f,
            )
            drawLine(
                color = Color.White,
                start = Offset(lineX, visibleTop),
                end = Offset(lineX, visibleBottom),
                strokeWidth = lineWidthPx,
            )
        }

        val labelTop = maxOf(with(density) { visibleTop.toDp() } + 12.dp, LABEL_TOP_MIN)
        if (split > LABEL_HIDE_FRACTION) {
            CompareLabel(
                originalLabel,
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = labelTop)
                    .offset { IntOffset((frame.left.coerceAtLeast(0f) + 12.dp.toPx()).roundToInt(), 0) },
            )
        }
        if (split < 1f - LABEL_HIDE_FRACTION) {
            val rightEdge = (frame.left + frame.width).coerceAtMost(containerWidth)
            CompareLabel(
                processedLabel,
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = labelTop)
                    .offset { IntOffset(-((containerWidth - rightEdge) + 12.dp.toPx()).roundToInt(), 0) },
            )
        }

        val stripWidthPx = with(density) { DRAG_STRIP_WIDTH.toPx() }
        val handleSizePx = with(density) { HANDLE_SIZE.toPx() }
        val handleY = visibleTop + (visibleBottom - visibleTop) * HANDLE_HEIGHT_FRACTION
        Box(
            Modifier
                .offset { IntOffset((lineX - stripWidthPx / 2f).roundToInt(), visibleTop.roundToInt()) }
                .size(DRAG_STRIP_WIDTH, with(density) { (visibleBottom - visibleTop).coerceAtLeast(0f).toDp() })
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val frameNow = currentFrame
                        val x = frameNow.xAt(currentSplit) + dragAmount
                        currentOnSplitChange(frameNow.fractionAt(x))
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { currentOnTap() })
                },
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White,
                contentColor = SakuroColors.Background,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            ((stripWidthPx - handleSizePx) / 2f).roundToInt(),
                            (handleY - visibleTop - handleSizePx / 2f).roundToInt(),
                        )
                    }
                    .size(HANDLE_SIZE),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Lucide.ChevronsLeftRight, null, Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun CompareLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 12.sp,
        maxLines = 1,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.core.player.Chapters
import kotlin.math.abs

@Composable
internal expect fun previewFrame(uri: String, positionMs: Long): ImageBitmap?

@Composable
internal fun TimelinePreview(
    uri: String?,
    positionMs: Long,
    originMs: Long,
    durationMs: Long,
    chapters: List<Chapter>,
) {
    val frame = uri?.let { previewFrame(it, positionMs) }
    val index = Chapters.indexAt(chapters, positionMs)
    val delta = positionMs - originMs
    val sign = if (delta < 0) "−" else "+"
    BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp)) {
        val width = minOf(168.dp, maxWidth)
        val fraction = (positionMs.toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        val x = (maxWidth * fraction - width / 2).coerceIn(0.dp, maxWidth - width)
        Surface(
            modifier = Modifier.width(width).absoluteOffset(x = x, y = (-42).dp)
                .wrapContentHeight(Alignment.Bottom, unbounded = true),
            color = SakuroColors.Background.copy(alpha = 0.94f),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, SakuroColors.TextPrimary.copy(alpha = 0.22f)),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (frame != null) Image(frame, null, Modifier.fillMaxWidth().height(92.dp))
                Text(
                    "${formatTime(positionMs)}  ·  $sign${formatTime(abs(delta))}",
                    Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = SakuroColors.TextPrimary,
                    maxLines = 1,
                )
                chapters.getOrNull(index)?.let {
                    Text(
                        it.displayTitle(index),
                        Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = SakuroColors.TextMuted,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

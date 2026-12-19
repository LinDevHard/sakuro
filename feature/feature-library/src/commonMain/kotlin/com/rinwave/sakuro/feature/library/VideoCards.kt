package com.rinwave.sakuro.feature.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.formatSize
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.WatchStatus
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.in_progress
import com.rinwave.sakuro.feature.library.resources.minutes_left
import com.rinwave.sakuro.feature.library.resources.unwatched
import com.rinwave.sakuro.feature.library.resources.watched
import org.jetbrains.compose.resources.stringResource

private fun thumbnailGradient() = Brush.linearGradient(listOf(SakuroColors.SurfaceElevated, SakuroColors.Twilight))

@Composable
internal fun ResumeCard(
    item: VideoItem,
    saved: PlaybackProgress,
    showStatus: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val minutes = (saved.durationMs - saved.positionMs - 1) / 60_000 + 1
    VideoSurface(saved.status.takeIf { showStatus }, modifier.width(288.dp).aspectRatio(16f / 9f), onClick) {
        VideoThumbnail(item.uri, Modifier.matchParentSize().background(thumbnailGradient()))
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))),
            ),
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Lucide.Play,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(42.dp).background(Color.White.copy(alpha = 0.22f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape).padding(10.dp),
            )
            Column {
                Text(
                    item.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(Res.string.minutes_left, minutes.toInt()),
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (showStatus) ProgressLine(saved)
    }
}

@Composable
internal fun VideoCard(
    item: VideoItem,
    progress: PlaybackProgress?,
    catalog: CatalogPreferences,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val saved = progress.takeIf { catalog.showStatus }
    val status = (progress?.status ?: WatchStatus.Unwatched).takeIf { catalog.showStatus }
    VideoSurface(status, modifier.fillMaxWidth(), onClick) {
        CatalogLayout(catalog, thumbnail = { width ->
            Box(
                width.aspectRatio(16f / 9f)
                    .background(thumbnailGradient()),
            ) {
                Icon(
                    Lucide.Film,
                    contentDescription = null,
                    tint = SakuroColors.TextMuted.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.Center).size(32.dp),
                )
                VideoThumbnail(item.uri, Modifier.matchParentSize())
                if (saved?.status == WatchStatus.Watched) {
                    Icon(
                        Lucide.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape).padding(4.dp),
                    )
                }
                if (catalog.showDuration && item.durationMs > 0) {
                    Text(
                        formatTime(item.durationMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                ProgressLine(saved)
            }
        }) {
            VideoDetails(item, catalog)
        }
    }
}

@Composable
private fun VideoDetails(item: VideoItem, catalog: CatalogPreferences) {
    val details = buildList {
        if (catalog.showResolution && item.width > 0 && item.height > 0) add("${item.width} × ${item.height}")
        if (catalog.showSize && item.sizeBytes > 0) add(formatSize(item.sizeBytes))
    }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            item.title,
            style = MaterialTheme.typography.bodyMedium,
            color = SakuroColors.TextPrimary,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (details.isNotEmpty()) {
            Text(
                details.joinToString(" · "),
                color = SakuroColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun VideoSurface(
    watchStatus: WatchStatus?,
    modifier: Modifier,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f)
    val status = stringResource(
        when (watchStatus) {
            WatchStatus.Watched -> Res.string.watched
            WatchStatus.InProgress -> Res.string.in_progress
            else -> Res.string.unwatched
        },
    )
    Box(
        modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }.clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .semantics { if (watchStatus != null) stateDescription = status }
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick),
    ) {
        content()
    }
}

@Composable
private fun BoxScope.ProgressLine(saved: PlaybackProgress?) {
    if (saved?.status != WatchStatus.InProgress) return
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxWidth(saved.fraction).height(3.dp).background(SakuroColors.AccentSakura))
    }
}

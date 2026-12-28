package com.rinwave.sakuro.feature.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroGlyph
import com.rinwave.sakuro.core.designsystem.SakuroScrimLabel
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.formatSize
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.WatchStatus
import com.rinwave.sakuro.core.media.displayTitle
import com.rinwave.sakuro.core.media.episodeOf
import com.rinwave.sakuro.core.ui.SharedStrings
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.continue_episode
import com.rinwave.sakuro.feature.library.resources.continue_watching
import com.rinwave.sakuro.feature.library.resources.folder_videos
import com.rinwave.sakuro.feature.library.resources.in_progress
import com.rinwave.sakuro.feature.library.resources.unwatched
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val ThumbnailGradient = Brush.linearGradient(listOf(SakuroColors.SurfaceElevated, SakuroColors.Twilight))
private val CardPadding = 6.dp

/** An unfinished video: its frame with a play mark and progress, the title and the time left. */
@Composable
internal fun ResumeCard(
    item: VideoItem,
    saved: PlaybackProgress,
    showStatus: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    PressableCard(saved.status.takeIf { showStatus }, modifier.width(264.dp), onClick) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large)
                    .background(ThumbnailGradient),
            ) {
                VideoThumbnail(item.uri, Modifier.matchParentSize())
                Icon(
                    Lucide.Play,
                    contentDescription = null,
                    tint = SakuroColors.TextPrimary,
                    modifier = Modifier.align(Alignment.BottomStart).padding(SakuroSpacing.sm).size(40.dp)
                        .background(SakuroColors.Background.copy(alpha = 0.72f), CircleShape)
                        .border(SakuroSize.hairline, Color.White.copy(alpha = 0.24f), CircleShape).padding(11.dp),
                )
                if (showStatus) ProgressLine(saved)
            }
            Column(Modifier.padding(horizontal = SakuroSpacing.xxs, vertical = SakuroSpacing.xs)) {
                Text(
                    item.displayTitle,
                    color = SakuroColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(SharedStrings.minutesLeft, saved.minutesLeft),
                    color = SakuroColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** Goes on with the series of an open folder in one tap. */
@Composable
internal fun ContinueButton(item: VideoItem, progress: PlaybackProgress?, onClick: () -> Unit) {
    val saved = progress?.takeIf { it.status == WatchStatus.InProgress }
    val episode = remember(item.title) { episodeOf(item.title)?.number }
    val label = when (episode) {
        null -> stringResource(Res.string.continue_watching)
        else -> stringResource(Res.string.continue_episode, episode)
    }
    val left = saved?.let { stringResource(SharedStrings.minutesLeft, it.minutesLeft) }
    PressableCard(watchStatus = null, Modifier.fillMaxWidth().cardFrame(), onClick, role = Role.Button) {
        Row(
            Modifier.fillMaxWidth().padding(SakuroSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SakuroGlyph(Lucide.Play)
            Column(Modifier.weight(1f)) {
                Text(label, color = SakuroColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(left, item.displayTitle).joinToString(" · "),
                    color = SakuroColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Rounded up, so that a started minute counts. */
private val PlaybackProgress.minutesLeft: Int get() = ((durationMs - positionMs - 1) / 60_000 + 1).toInt()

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
    PressableCard(status, modifier.fillMaxWidth().cardFrame(), onClick) {
        CatalogLayout(catalog, thumbnail = { width ->
            Box(width.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium).background(ThumbnailGradient)) {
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
                        modifier = Modifier.align(Alignment.TopEnd).padding(SakuroSpacing.xs).size(24.dp)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape).padding(5.dp),
                    )
                }
                if (catalog.showDuration && item.durationMs > 0) {
                    SakuroScrimLabel(
                        formatTime(item.durationMs),
                        Modifier.align(Alignment.BottomEnd).padding(SakuroSpacing.xs),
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
    Column(Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xs)) {
        Text(
            item.displayTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SakuroColors.TextPrimary,
            // Small cards share a row and stay equally tall whatever the length of their titles.
            minLines = if (catalog.view == CatalogView.Grid) 2 else 1,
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

/** A folder shown as a collage of its first videos with the name and count under it. */
@Composable
internal fun FolderCard(folder: VideoFolder, name: String, catalog: CatalogPreferences, onClick: () -> Unit) {
    PressableCard(watchStatus = null, Modifier.fillMaxWidth(), onClick) {
        CatalogLayout(catalog, thumbnail = { width ->
            FolderCollage(folder.items, width.aspectRatio(3f / 2f).clip(MaterialTheme.shapes.large))
        }) {
            Column(Modifier.padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xs)) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = SakuroColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(Res.plurals.folder_videos, folder.count, folder.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = SakuroColors.TextMuted,
                    maxLines = 1,
                )
                folder.location?.let { location ->
                    Text(
                        location,
                        style = MaterialTheme.typography.bodySmall,
                        color = SakuroColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderCollage(items: List<VideoItem>, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(CollageGap)) {
        CollageTile(items.first(), Modifier.weight(2f).fillMaxHeight())
        if (items.size > 1) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CollageGap)) {
                items.subList(1, minOf(items.size, COLLAGE_TILES)).forEach { item ->
                    CollageTile(item, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

private val CollageGap = 3.dp
private const val COLLAGE_TILES = 3

@Composable
private fun CollageTile(item: VideoItem, modifier: Modifier) {
    VideoThumbnail(item.uri, modifier.background(ThumbnailGradient))
}

@Composable
private fun Modifier.cardFrame(): Modifier {
    val shape = MaterialTheme.shapes.large
    return background(SakuroColors.Surface, shape)
        .border(SakuroSize.hairline, SakuroColors.Twilight.copy(alpha = 0.45f), shape)
        .padding(CardPadding)
}

/** A clickable card that gives way slightly under the finger and reads out its watch status. */
@Composable
private fun PressableCard(
    watchStatus: WatchStatus?,
    modifier: Modifier,
    onClick: () -> Unit,
    role: Role? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f)
    val status = stringResource(
        when (watchStatus) {
            WatchStatus.Watched -> SharedStrings.watched
            WatchStatus.InProgress -> Res.string.in_progress
            else -> Res.string.unwatched
        },
    )
    Box(
        Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }.semantics { if (watchStatus != null) stateDescription = status }
            .clickable(source, indication = null, role = role, onClick = onClick),
    ) {
        Box(modifier, content = content)
        // Only the ripple is clipped: a rounded clip around the whole card costs a pass per frame.
        Box(Modifier.matchParentSize().clip(MaterialTheme.shapes.large).indication(source, LocalIndication.current))
    }
}

@Composable
private fun BoxScope.ProgressLine(saved: PlaybackProgress?) {
    if (saved?.status != WatchStatus.InProgress) return
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxWidth(saved.fraction).height(3.dp).background(SakuroColors.AccentSakura))
    }
}

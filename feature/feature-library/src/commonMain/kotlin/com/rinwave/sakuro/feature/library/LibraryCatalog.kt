package com.rinwave.sakuro.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import com.rinwave.sakuro.core.designsystem.SakuroBreakpoints
import com.rinwave.sakuro.core.designsystem.SakuroSectionHeader
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.FOLDER_OTHER
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.VideoSection
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.continue_watching
import com.rinwave.sakuro.feature.library.resources.folder_other
import org.jetbrains.compose.resources.stringResource

/** Space between the catalog and the window edges. */
internal val CatalogMargin: Dp = SakuroSpacing.md

@Composable
internal fun VideoGrid(
    sections: List<VideoSection>,
    catalog: CatalogPreferences,
    progress: Map<String, PlaybackProgress>,
    recentUris: List<String>,
    gridState: LazyGridState,
    gridPadding: PaddingValues,
    notice: (@Composable () -> Unit)?,
    onClick: (VideoItem) -> Unit,
    /** The video the "Continue" button of an open folder leads to. */
    next: VideoItem? = null,
    onContinue: (VideoItem) -> Unit = onClick,
) {
    val continued = next.takeIf { catalog.showContinue }
    val recent = remember(sections, recentUris, catalog.showContinue, continued?.uri) {
        if (!catalog.showContinue || recentUris.isEmpty()) return@remember emptyList()
        // The button already offers that one.
        val wanted = recentUris.toSet() - setOfNotNull(continued?.uri)
        val videos = sections.asSequence().flatMap { it.items }
            .filter { it.uri in wanted }.associateBy { it.uri }
        recentUris.mapNotNull(videos::get)
    }
    CatalogGrid(catalog, gridState, gridPadding, notice) {
        if (continued != null) {
            item(key = "next", span = { GridItemSpan(maxLineSpan) }, contentType = "next") {
                ContinueButton(continued, progress[continued.uri]) { onContinue(continued) }
            }
        }
        if (recent.isNotEmpty()) {
            item(key = "continue", span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                ContinueWatching(recent, progress, catalog.showStatus, onClick)
            }
        }
        sections.forEach { section ->
            section.bucket?.let { bucket ->
                item(key = "section:$bucket", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    SakuroSectionHeader(bucket.label(), Modifier.padding(top = SakuroSpacing.xs))
                }
            }
            items(section.items, key = { "video:${it.id}" }, contentType = { "video" }) { item ->
                VideoCard(item, progress[item.uri], catalog, Modifier) { onClick(item) }
            }
        }
    }
}

@Composable
internal fun FolderGrid(
    folders: List<VideoFolder>,
    catalog: CatalogPreferences,
    gridState: LazyGridState,
    gridPadding: PaddingValues,
    notice: (@Composable () -> Unit)?,
    onOpen: (VideoFolder) -> Unit,
) {
    CatalogGrid(catalog, gridState, gridPadding, notice) {
        items(folders, key = { "folder:${it.key}" }, contentType = { "folder" }) { folder ->
            FolderCard(folder, folderLabel(folder.name), catalog) { onOpen(folder) }
        }
    }
}

@Composable
private fun CatalogGrid(
    catalog: CatalogPreferences,
    state: LazyGridState,
    padding: PaddingValues,
    notice: (@Composable () -> Unit)?,
    content: LazyGridScope.() -> Unit,
) {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    LazyVerticalGrid(
        columns = catalog.columns(expanded = windowWidth >= SakuroBreakpoints.expandedWidth),
        state = state,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (notice != null) {
            item(key = "notice", span = { GridItemSpan(maxLineSpan) }, contentType = "notice") { notice() }
        }
        content()
    }
}

@Composable
private fun ContinueWatching(
    videos: List<VideoItem>,
    progress: Map<String, PlaybackProgress>,
    showStatus: Boolean,
    onClick: (VideoItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
        SakuroSectionHeader(stringResource(Res.string.continue_watching))
        LazyRow(
            Modifier.bleed(CatalogMargin),
            contentPadding = PaddingValues(horizontal = CatalogMargin),
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            items(videos, key = { it.id }) { video ->
                progress[video.uri]?.let { saved ->
                    ResumeCard(video, saved, showStatus, Modifier) { onClick(video) }
                }
            }
        }
    }
}

/** Lets a row scroll all the way to the edges of a parent that has a side margin. */
private fun Modifier.bleed(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = extra * 2))
    layout(placeable.width - extra * 2, placeable.height) { placeable.place(-extra, 0) }
}

/** The catch-all "Other" folder shows a localized label; real folders keep their name. */
@Composable
internal fun folderLabel(name: String): String =
    if (name == FOLDER_OTHER) stringResource(Res.string.folder_other) else name

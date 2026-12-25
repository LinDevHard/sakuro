package com.rinwave.sakuro.feature.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowDownUp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Network
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Settings
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroEmptyState
import com.rinwave.sakuro.core.designsystem.SakuroSectionHeader
import com.rinwave.sakuro.core.designsystem.SakuroSegment
import com.rinwave.sakuro.core.designsystem.SakuroSegmented
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.FOLDER_OTHER
import com.rinwave.sakuro.core.media.LibrarySort
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.core.media.VideoFolder
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.media.VideoSection
import com.rinwave.sakuro.core.ui.label
import com.rinwave.sakuro.core.ui.rememberVideoFilePicker
import com.rinwave.sakuro.feature.library.LibraryComponent.Tab
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.action_settings
import com.rinwave.sakuro.feature.library.resources.catalog_hidden
import com.rinwave.sakuro.feature.library.resources.catalog_hidden_desc
import com.rinwave.sakuro.feature.library.resources.continue_watching
import com.rinwave.sakuro.feature.library.resources.entry_connect_library
import com.rinwave.sakuro.feature.library.resources.entry_library_access_description
import com.rinwave.sakuro.feature.library.resources.entry_open_one_file
import com.rinwave.sakuro.feature.library.resources.folder_other
import com.rinwave.sakuro.feature.library.resources.library_empty_subtitle
import com.rinwave.sakuro.feature.library.resources.library_empty_title
import com.rinwave.sakuro.feature.library.resources.library_network
import com.rinwave.sakuro.feature.library.resources.sort
import com.rinwave.sakuro.feature.library.resources.sort_ascending
import com.rinwave.sakuro.feature.library.resources.sort_by
import com.rinwave.sakuro.feature.library.resources.sort_descending
import com.rinwave.sakuro.feature.library.resources.tab_folders
import com.rinwave.sakuro.feature.library.resources.tab_videos
import org.jetbrains.compose.resources.stringResource

@Composable
public fun LibraryScreen(component: LibraryComponent) {
    val state by component.state.collectAsState()
    val progress by component.progress.collectAsState()
    val openFilePicker = rememberVideoFilePicker(component::onFilePicked)
    val connectLibrary = rememberConnectMediaLibrary()
    var sortSheetOpen by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = openFilePicker,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Lucide.FolderOpen, contentDescription = null, Modifier.size(20.dp)) },
                text = { Text(stringResource(Res.string.entry_open_one_file)) },
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        // Let the grids scroll behind the navigation bar and clear the FAB at the end.
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                )
                .consumeWindowInsets(padding),
        ) {
            LibraryHeader(
                onNetwork = component::openNetwork,
                onRefresh = component::refresh,
                onSettings = component::openSettings,
            )
            if (connectLibrary != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = SakuroSpacing.xs)) {
                    Text(
                        stringResource(Res.string.entry_library_access_description),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SakuroAction(
                        title = stringResource(Res.string.entry_connect_library),
                        fillWidth = false,
                        modifier = Modifier.padding(top = SakuroSpacing.xs),
                        onClick = connectLibrary,
                    )
                }
            }
            CatalogControls(
                state = state,
                onView = component::changeView,
                onSelectTab = component::selectTab,
                onBack = component::onBack,
                onOpenSort = { sortSheetOpen = true },
            )
            LibraryContent(state, component, progress, padding)
        }
    }

    if (sortSheetOpen) {
        SortSheet(
            current = state.sortOrder,
            onField = component::setSortField,
            onToggleDirection = component::toggleSortDirection,
            onDismiss = { sortSheetOpen = false },
        )
    }
}

@Composable
private fun LibraryContent(
    state: LibraryComponent.State,
    component: LibraryComponent,
    progress: Map<String, PlaybackProgress>,
    insets: PaddingValues,
) {
    val gridPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = 2.dp,
        bottom = insets.calculateBottomPadding() + 96.dp,
    )
    when {
        state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }

        state.isEmpty -> EmptyLibrary(state.allHidden)

        else -> AnimatedContent(
            targetState = state.tab to state.openFolder,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "catalog",
        ) { (tab, folder) ->
            if (tab == Tab.Folders && folder == null) {
                FolderGrid(state.folders, state.catalog, gridPadding, component::openFolder)
            } else {
                val recentUris by component.recentUris.collectAsState()
                VideoGrid(state.sections, state.catalog, progress, recentUris, gridPadding, component::onVideoClick)
            }
        }
    }
}

@Composable
private fun LibraryHeader(onNetwork: () -> Unit, onRefresh: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "SAKURO",
                style = MaterialTheme.typography.titleLarge.copy(
                    letterSpacing = 7.sp,
                    fontWeight = FontWeight.Light,
                ),
                color = SakuroColors.AccentSakura,
            )
            Text(
                text = "BY RINWAVE",
                fontSize = 9.sp,
                letterSpacing = 4.sp,
                color = SakuroColors.TextMuted,
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onNetwork) {
            Icon(
                Lucide.Network,
                stringResource(Res.string.library_network),
                tint = SakuroColors.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onRefresh) {
            Icon(
                Lucide.RefreshCw,
                stringResource(SakuroStrings.refresh),
                tint = SakuroColors.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onSettings) {
            Icon(
                Lucide.Settings,
                stringResource(Res.string.action_settings),
                tint = SakuroColors.TextMuted,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun CatalogControls(
    state: LibraryComponent.State,
    onView: (CatalogView) -> Unit,
    onSelectTab: (Tab) -> Unit,
    onBack: () -> Unit,
    onOpenSort: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = SakuroSpacing.md, end = SakuroSpacing.sm, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val folder = state.openFolder
        if (folder != null) {
            IconButton(onClick = onBack) {
                Icon(
                    Lucide.ArrowLeft,
                    stringResource(SakuroStrings.back),
                    tint = SakuroColors.TextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = folderLabel(folder),
                style = MaterialTheme.typography.titleMedium,
                color = SakuroColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Box(Modifier.weight(1f).padding(end = SakuroSpacing.xs)) {
                SakuroSegmented(
                    segments = listOf(
                        SakuroSegment(Tab.Videos, stringResource(Res.string.tab_videos)),
                        SakuroSegment(Tab.Folders, stringResource(Res.string.tab_folders)),
                    ),
                    selected = state.tab,
                    onSelect = onSelectTab,
                    // Two short labels: do not stretch them across a tablet.
                    modifier = Modifier.widthIn(max = 360.dp),
                )
            }
        }
        ViewButton(state.catalog.view, onView)
        SortButton(order = state.sortOrder, onClick = onOpenSort)
    }
}

@Composable
private fun SortButton(order: SortOrder, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Lucide.ArrowDownUp,
            stringResource(Res.string.sort) + " · " + order.field.label(),
            tint = SakuroColors.AccentSakura,
        )
    }
}

@Composable
private fun VideoGrid(
    sections: List<VideoSection>,
    catalog: CatalogPreferences,
    progress: Map<String, PlaybackProgress>,
    recentUris: List<String>,
    gridPadding: PaddingValues,
    onClick: (VideoItem) -> Unit,
) {
    val recent = remember(sections, recentUris, catalog.showContinue) {
        if (!catalog.showContinue || recentUris.isEmpty()) return@remember emptyList()
        val wanted = recentUris.toSet()
        val videos = sections.asSequence().flatMap { it.items }
            .filter { it.uri in wanted }.associateBy { it.uri }
        recentUris.mapNotNull(videos::get)
    }
    LazyVerticalGrid(
        columns = catalog.columns(),
        contentPadding = gridPadding,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (recent.isNotEmpty()) {
            item(key = "continue", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs)) {
                    SakuroSectionHeader(stringResource(Res.string.continue_watching))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
                        items(recent, key = { it.id }) { video ->
                            progress[video.uri]?.let { saved ->
                                ResumeCard(video, saved, catalog.showStatus, Modifier.animateItem()) {
                                    onClick(video)
                                }
                            }
                        }
                    }
                }
            }
        }
        sections.forEach { section ->
            section.bucket?.let { bucket ->
                item(span = { GridItemSpan(maxLineSpan) }) { SakuroSectionHeader(bucket.label()) }
            }
            items(section.items, key = { "video:${it.id}" }) { item ->
                VideoCard(item, progress[item.uri], catalog, Modifier.animateItem()) { onClick(item) }
            }
        }
    }
}

@Composable
private fun FolderGrid(
    folders: List<VideoFolder>,
    catalog: CatalogPreferences,
    gridPadding: PaddingValues,
    onOpen: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = catalog.columns(),
        contentPadding = gridPadding,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(folders, key = { it.name }) { folder ->
            FolderCard(folder, catalog) { onOpen(folder.name) }
        }
    }
}

@Composable
private fun EmptyLibrary(hidden: Boolean) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        SakuroEmptyState(
            icon = Lucide.Film,
            title = stringResource(if (hidden) Res.string.catalog_hidden else Res.string.library_empty_title),
            message = stringResource(if (hidden) Res.string.catalog_hidden_desc else Res.string.library_empty_subtitle),
        )
    }
}

@Composable
private fun FolderCard(folder: VideoFolder, catalog: CatalogPreferences, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
    ) {
        CatalogLayout(catalog, thumbnail = { width ->
            Box(
                width
                    .aspectRatio(16f / 9f)
                    .background(Brush.linearGradient(listOf(SakuroColors.SurfaceElevated, SakuroColors.Twilight))),
            ) {
                VideoThumbnail(uri = folder.cover.uri, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(SakuroColors.Background.copy(alpha = 0.28f)))
                Icon(
                    Lucide.Folder,
                    contentDescription = null,
                    tint = SakuroColors.TextPrimary.copy(alpha = 0.9f),
                    modifier = Modifier.size(30.dp).align(Alignment.Center),
                )
                Text(
                    text = "${folder.count}",
                    style = MaterialTheme.typography.labelMedium,
                    color = SakuroColors.TextPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(SakuroColors.Background.copy(alpha = 0.7f), CircleShape)
                        .padding(horizontal = SakuroSpacing.xs, vertical = 3.dp),
                )
            }
        }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.sm, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Lucide.Folder,
                    contentDescription = null,
                    tint = SakuroColors.AccentLavender,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = folderLabel(folder.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SakuroColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The catch-all "Other" folder shows a localized label; real folders keep their name. */
@Composable
private fun folderLabel(name: String): String =
    if (name == FOLDER_OTHER) stringResource(Res.string.folder_other) else name

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(
    current: SortOrder,
    onField: (LibrarySort) -> Unit,
    onToggleDirection: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SakuroColors.Surface,
        sheetState = rememberModalBottomSheetState(),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 28.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = SakuroSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.sort_by),
                    style = MaterialTheme.typography.titleMedium,
                    color = SakuroColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                DirectionToggle(descending = current.descending, onClick = onToggleDirection)
            }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs)) {
                LibrarySort.entries.forEach { field ->
                    SakuroChoice(field.label(), field == current.field) { onField(field) }
                }
            }
        }
    }
}

@Composable
private fun DirectionToggle(descending: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(SakuroColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = SakuroSpacing.sm, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Lucide.ArrowDownUp,
            contentDescription = null,
            tint = SakuroColors.AccentSakura,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = if (descending) {
                stringResource(Res.string.sort_descending)
            } else {
                stringResource(Res.string.sort_ascending)
            },
            style = MaterialTheme.typography.labelMedium,
            color = SakuroColors.TextPrimary,
        )
    }
}

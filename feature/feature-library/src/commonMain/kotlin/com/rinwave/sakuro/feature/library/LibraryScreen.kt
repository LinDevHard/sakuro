package com.rinwave.sakuro.feature.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Images
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.SlidersHorizontal
import com.rinwave.sakuro.core.designsystem.EclipseLoader
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroBarAction
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroEmptyState
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroSectionScaffold
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.SakuroWordmark
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.ui.rememberVideoFilePicker
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.action_more
import com.rinwave.sakuro.feature.library.resources.action_settings
import com.rinwave.sakuro.feature.library.resources.catalog_hidden
import com.rinwave.sakuro.feature.library.resources.catalog_hidden_desc
import com.rinwave.sakuro.feature.library.resources.display_options
import com.rinwave.sakuro.feature.library.resources.entry_connect_library
import com.rinwave.sakuro.feature.library.resources.entry_connect_title
import com.rinwave.sakuro.feature.library.resources.entry_library_access_description
import com.rinwave.sakuro.feature.library.resources.entry_open_one_file
import com.rinwave.sakuro.feature.library.resources.library_empty_subtitle
import com.rinwave.sakuro.feature.library.resources.library_empty_title
import com.rinwave.sakuro.feature.library.resources.library_partial_access
import org.jetbrains.compose.resources.stringResource

/** [bottomInset] is the height of the host's navigation, which floats over the content. */
@Composable
public fun LibraryScreen(component: LibraryComponent, bottomInset: Dp = 0.dp) {
    val state by component.state.collectAsState()
    val openFile = rememberVideoFilePicker(component::onFilePicked)
    val connectLibrary = rememberConnectMediaLibrary()
    var displaySheetOpen by remember { mutableStateOf(false) }
    val videosGrid = rememberLazyGridState()
    val foldersGrid = rememberLazyGridState()
    val folderGrid = rememberSaveable(state.openFolder, saver = LazyGridState.Saver) { LazyGridState() }
    val activeGrid = when {
        state.openFolder != null -> folderGrid
        state.tab == LibraryTab.Folders -> foldersGrid
        else -> videosGrid
    }
    SakuroSectionScaffold(
        bottomInset = bottomInset,
        isScrolled = { activeGrid.canScrollBackward },
        navigationIcon = {
            if (state.openFolder != null) {
                SakuroBarAction(Lucide.ArrowLeft, stringResource(SakuroStrings.back), component::onBack)
            }
        },
        title = { LibraryTitle(state.openFolder?.name) },
        actions = {
            SakuroBarAction(Lucide.FolderOpen, stringResource(Res.string.entry_open_one_file), openFile)
            if (!state.isLoading && !state.isEmpty) {
                SakuroBarAction(Lucide.SlidersHorizontal, stringResource(Res.string.display_options)) {
                    displaySheetOpen = true
                }
            }
            MoreMenu(component::refresh, component::openSettings)
        },
    ) { padding ->
        RefreshableContent(state.isRefreshing, component::refresh, padding) {
            LibraryContent(
                state = state,
                component = component,
                videosGrid = videosGrid,
                foldersGrid = foldersGrid,
                folderGrid = folderGrid,
                insets = padding,
                onConnect = connectLibrary,
                onOpenFile = openFile,
            )
        }
    }

    if (displaySheetOpen) {
        DisplaySheet(
            view = state.catalog.view,
            order = state.sortOrder,
            onView = component::changeView,
            onField = component::setSortField,
            onToggleDirection = component::toggleSortDirection,
            onDismiss = { displaySheetOpen = false },
        )
    }
}

/** The logo at the top level, or the name of the open folder. */
@Composable
private fun LibraryTitle(folder: String?) {
    if (folder == null) {
        SakuroWordmark()
    } else {
        Text(
            folderLabel(folder),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MoreMenu(onRefresh: () -> Unit, onSettings: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    @Composable
    fun Item(icon: ImageVector, label: String, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = {
            Icon(icon, null, tint = SakuroColors.TextMuted, modifier = Modifier.size(SakuroSize.icon))
        },
        onClick = {
            expanded = false
            onClick()
        },
    )
    Box {
        SakuroBarAction(Lucide.EllipsisVertical, stringResource(Res.string.action_more)) { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = MaterialTheme.shapes.medium,
            containerColor = SakuroColors.SurfaceElevated,
        ) {
            Item(Lucide.RefreshCw, stringResource(SakuroStrings.refresh), onRefresh)
            Item(Lucide.Settings, stringResource(Res.string.action_settings), onSettings)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefreshableContent(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    insets: PaddingValues,
    content: @Composable () -> Unit,
) {
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pull,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pull,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = insets.calculateTopPadding()),
                containerColor = SakuroColors.SurfaceElevated,
                color = SakuroColors.AccentSakura,
            )
        },
    ) { content() }
}

@Composable
private fun LibraryContent(
    state: LibraryComponent.State,
    component: LibraryComponent,
    videosGrid: LazyGridState,
    foldersGrid: LazyGridState,
    folderGrid: LazyGridState,
    insets: PaddingValues,
    onConnect: (() -> Unit)?,
    onOpenFile: () -> Unit,
) {
    val direction = LocalLayoutDirection.current
    // The grids scroll behind the top bar, the dock and the navigation bar.
    val gridPadding = PaddingValues(
        start = insets.calculateStartPadding(direction) + CatalogMargin,
        top = insets.calculateTopPadding() + SakuroSpacing.xs,
        end = insets.calculateEndPadding(direction) + CatalogMargin,
        bottom = insets.calculateBottomPadding() + SakuroSpacing.md,
    )
    val notice: (@Composable () -> Unit)? = onConnect?.let { connect -> { PartialAccessNotice(connect) } }
    when {
        state.isLoading -> Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
            EclipseLoader()
        }

        state.isEmpty -> EmptyLibrary(state.allHidden, onConnect, onOpenFile, insets)

        else -> AnimatedContent(
            targetState = state.tab to state.openFolder,
            transitionSpec = {
                fadeIn(tween(SakuroMotion.SelectionMillis)) togetherWith fadeOut(tween(SakuroMotion.HudExitMillis))
            },
            label = "catalog",
        ) { (tab, folder) ->
            if (tab == LibraryTab.Folders && folder == null) {
                FolderGrid(state.folders, state.catalog, foldersGrid, gridPadding, notice) {
                    component.openFolder(OpenFolder(it.key, it.name))
                }
            } else {
                val progress: Map<String, PlaybackProgress> by component.progress.collectAsState()
                val recentUris by component.recentUris.collectAsState()
                VideoGrid(
                    sections = state.sections,
                    catalog = state.catalog,
                    progress = progress,
                    recentUris = recentUris,
                    gridState = if (folder == null) videosGrid else folderGrid,
                    gridPadding = gridPadding,
                    notice = notice,
                    onClick = component::onVideoClick,
                    next = state.nextToWatch.takeIf { folder != null && folder == state.openFolder },
                    onContinue = component::onContinue,
                )
            }
        }
    }
}

/** Android 14 lets people share only some videos; offer the rest without hiding those. */
@Composable
private fun PartialAccessNotice(onConnect: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(SakuroColors.SurfaceElevated, MaterialTheme.shapes.large)
            .padding(start = SakuroSpacing.md, top = SakuroSpacing.sm, end = SakuroSpacing.xs),
    ) {
        Text(
            stringResource(Res.string.library_partial_access),
            style = MaterialTheme.typography.bodyMedium,
            color = SakuroColors.TextPrimary,
        )
        TextButton(onClick = onConnect, Modifier.align(Alignment.End)) {
            Text(stringResource(Res.string.entry_connect_library))
        }
    }
}

@Composable
private fun EmptyLibrary(hidden: Boolean, onConnect: (() -> Unit)?, onOpenFile: () -> Unit, insets: PaddingValues) {
    // Scrollable, so that pull to refresh works here too and large text stays reachable.
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets),
        contentAlignment = Alignment.Center,
    ) {
        when {
            hidden -> SakuroEmptyState(
                Lucide.EyeOff,
                stringResource(Res.string.catalog_hidden),
                stringResource(Res.string.catalog_hidden_desc),
            )

            onConnect != null -> SakuroEmptyState(
                Lucide.Images,
                stringResource(Res.string.entry_connect_title),
                stringResource(Res.string.entry_library_access_description),
            ) {
                SakuroAction(stringResource(Res.string.entry_connect_library), fillWidth = false, onClick = onConnect)
                TextButton(onClick = onOpenFile) { Text(stringResource(Res.string.entry_open_one_file)) }
            }

            else -> SakuroEmptyState(
                Lucide.Film,
                stringResource(Res.string.library_empty_title),
                stringResource(Res.string.library_empty_subtitle),
            ) {
                SakuroAction(stringResource(Res.string.entry_open_one_file), fillWidth = false, onClick = onOpenFile)
            }
        }
    }
}

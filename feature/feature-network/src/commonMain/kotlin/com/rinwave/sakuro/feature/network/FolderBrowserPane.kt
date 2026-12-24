package com.rinwave.sakuro.feature.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownUp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SearchX
import com.composables.icons.lucide.X
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroBadge
import com.rinwave.sakuro.core.designsystem.SakuroBreadcrumbs
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroEmptyState
import com.rinwave.sakuro.core.designsystem.SakuroGlyph
import com.rinwave.sakuro.core.designsystem.SakuroListTile
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSkeleton
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroTextField
import com.rinwave.sakuro.core.designsystem.SettingsTopBar
import com.rinwave.sakuro.core.designsystem.formatSize
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.media.WatchStatus
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.VideoFileName
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.ui.LocalNetworkAccess
import com.rinwave.sakuro.feature.network.resources.Res
import com.rinwave.sakuro.feature.network.resources.network_edit
import com.rinwave.sakuro.feature.network.resources.network_folder_empty
import com.rinwave.sakuro.feature.network.resources.network_folder_empty_hint
import com.rinwave.sakuro.feature.network.resources.network_loading
import com.rinwave.sakuro.feature.network.resources.network_local_allow
import com.rinwave.sakuro.feature.network.resources.network_refresh
import com.rinwave.sakuro.feature.network.resources.network_retry
import com.rinwave.sakuro.feature.network.resources.network_search
import com.rinwave.sakuro.feature.network.resources.network_search_close
import com.rinwave.sakuro.feature.network.resources.network_search_empty
import com.rinwave.sakuro.feature.network.resources.network_search_empty_hint
import com.rinwave.sakuro.feature.network.resources.network_sort_name
import com.rinwave.sakuro.feature.network.resources.network_sort_newest
import com.rinwave.sakuro.feature.network.resources.network_watched
import org.jetbrains.compose.resources.stringResource

/** One server's folders and videos. */
@Composable
internal fun FolderBrowserPane(component: NetworkComponent, browser: FolderBrowser, localNetwork: LocalNetworkAccess) {
    val state by browser.state.collectAsState()
    val progress by component.progress.collectAsState()
    val folderStates = rememberSaveableStateHolder()
    val server = browser.server
    val trail = remember(browser, state.path) { browser.trail(state.path) }

    SettingsTopBar(server.displayName, component::onBack) {
        Row {
            IconButton(
                onClick = { browser.search(if (state.query == null) "" else null) },
                enabled = !state.isEmpty,
            ) {
                Icon(
                    Lucide.Search,
                    stringResource(Res.string.network_search),
                    tint = if (state.query == null) SakuroColors.TextMuted else SakuroColors.AccentSakura,
                    modifier = Modifier.size(SakuroSize.icon),
                )
            }
            SortMenu(state.sort, browser::setSort)
            IconButton(onClick = browser::refresh, enabled = !state.isLoading) {
                Icon(
                    Lucide.RefreshCw,
                    stringResource(Res.string.network_refresh),
                    tint = SakuroColors.TextMuted,
                    modifier = Modifier.size(SakuroSize.icon),
                )
            }
        }
    }
    state.query?.let { SearchField(it, browser::search) }
    if (trail.size > 1) {
        SakuroBreadcrumbs(
            steps = trail.mapIndexed { index, path ->
                if (index == 0) server.displayName else path.substringAfterLast('/')
            },
            onStep = { browser.open(trail[it]) },
            modifier = Modifier.padding(horizontal = SakuroSpacing.xs),
        )
    }
    // A thin line instead of a spinner: the old listing stays readable while it refreshes.
    Box(Modifier.fillMaxWidth().height(2.dp)) {
        if (state.isLoading && !state.isEmpty) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().height(2.dp),
                color = server.protocol.accent,
                trackColor = SakuroColors.Surface,
            )
        }
    }
    folderStates.SaveableStateProvider(state.path) {
        val failure = state.failure
        when {
            failure != null -> FailurePane(
                failure,
                localNetwork,
                onRetry = browser::refresh,
                onEdit = {
                    component.onBackToHub()
                    component.editServer(server)
                }.takeIf { server.protocol.isAddedByAddress },
            )
            state.isLoading && state.isEmpty -> Box(Modifier.padding(SakuroSpacing.md)) {
                SakuroSkeleton(stringResource(Res.string.network_loading))
            }
            state.isEmpty -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.Center) {
                SakuroEmptyState(
                    Lucide.FolderOpen,
                    stringResource(Res.string.network_folder_empty),
                    stringResource(Res.string.network_folder_empty_hint),
                    accent = server.protocol.accent,
                )
            }
            state.foundFolders.isEmpty() && state.foundVideos.isEmpty() ->
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
                    SakuroEmptyState(
                        Lucide.SearchX,
                        stringResource(Res.string.network_search_empty),
                        stringResource(Res.string.network_search_empty_hint),
                        accent = server.protocol.accent,
                    )
                }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(340.dp),
                contentPadding = listPadding(),
                horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.foundFolders, key = { "folder:${it.path}" }) { folder ->
                    FolderTile(folder, Modifier.animateItem()) { browser.open(folder.path) }
                }
                items(state.foundVideos, key = { "video:${it.path}" }) { video ->
                    val saved = progress[NetworkMediaUri(server.id, video.path).toString()]
                    VideoTile(video, saved, Modifier.animateItem()) { component.play(server, video) }
                }
            }
        }
    }
}

/** Narrows the list as the user types. */
@Composable
private fun SearchField(query: String, onQuery: (String?) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SakuroTextField(
        value = query,
        onValueChange = onQuery,
        label = stringResource(Res.string.network_search),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        trailing = {
            IconButton(onClick = { onQuery(null) }) {
                Icon(
                    Lucide.X,
                    stringResource(Res.string.network_search_close),
                    tint = SakuroColors.TextMuted,
                    modifier = Modifier.size(SakuroSize.icon),
                )
            }
        },
        modifier = Modifier.padding(horizontal = SakuroSpacing.md).focusRequester(focus),
    )
}

@Composable
private fun FolderTile(folder: NetworkEntry, modifier: Modifier, onOpen: () -> Unit) {
    SakuroListTile(
        title = folder.name,
        onClick = onOpen,
        modifier = modifier,
        leading = { SakuroGlyph(Lucide.Folder, accent = SakuroColors.AccentLavender) },
        trailing = {
            Icon(Lucide.ChevronRight, null, tint = SakuroColors.TextMuted, modifier = Modifier.size(SakuroSize.icon))
        },
    )
}

@Composable
private fun VideoTile(video: NetworkEntry, saved: PlaybackProgress?, modifier: Modifier, onPlay: () -> Unit) {
    val status = saved?.status ?: WatchStatus.Unwatched
    SakuroListTile(
        title = VideoFileName.title(video.name),
        onClick = onPlay,
        modifier = modifier,
        accent = if (status == WatchStatus.InProgress) SakuroColors.AccentSakura else SakuroColors.Twilight,
        leading = { SakuroGlyph(if (status == WatchStatus.InProgress) Lucide.Play else Lucide.Film) },
        trailing = if (status == WatchStatus.Watched) {
            {
                Icon(
                    Lucide.CircleCheck,
                    stringResource(Res.string.network_watched),
                    tint = SakuroColors.AccentSakura,
                    modifier = Modifier.size(SakuroSize.icon),
                )
            }
        } else {
            null
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
        ) {
            SakuroBadge(video.extension.uppercase())
            val length = if (video.durationMs > 0) formatTime(video.durationMs) else ""
            Detail(listOf(length, formatSize(video.sizeBytes)).filter { it.isNotEmpty() }.joinToString(" · "))
        }
        if (saved != null && status == WatchStatus.InProgress) WatchLine(saved)
    }
}

@Composable
private fun FailurePane(
    failure: RemoteFailure,
    localNetwork: LocalNetworkAccess,
    onRetry: () -> Unit,
    /** Null when there is no address or account to correct. */
    onEdit: (() -> Unit)?,
) {
    val text = failure.text(localNetwork)
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.Center) {
        SakuroEmptyState(text.icon, stringResource(text.title), stringResource(text.hint)) {
            if (failure.blockedBy(localNetwork)) {
                SakuroAction(
                    stringResource(Res.string.network_local_allow),
                    enabled = true,
                    onClick = { localNetwork.allow(onRetry) },
                )
            } else {
                SakuroAction(stringResource(Res.string.network_retry), enabled = true, onClick = onRetry)
            }
            onEdit?.let { TextButton(onClick = it) { Text(stringResource(Res.string.network_edit)) } }
        }
    }
}

@Composable
private fun SortMenu(selected: FolderSort, onSelect: (FolderSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val labels = mapOf(
        FolderSort.Name to stringResource(Res.string.network_sort_name),
        FolderSort.Newest to stringResource(Res.string.network_sort_newest),
    )
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Lucide.ArrowDownUp,
                labels[selected],
                tint = SakuroColors.TextMuted,
                modifier = Modifier.size(SakuroSize.icon),
            )
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            labels.forEach { (sort, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = {
                        if (sort == selected) {
                            Icon(
                                Lucide.Check, null,
                                tint = SakuroColors.AccentSakura, modifier = Modifier.size(SakuroSize.icon),
                            )
                        }
                    },
                    onClick = {
                        open = false
                        onSelect(sort)
                    },
                )
            }
        }
    }
}

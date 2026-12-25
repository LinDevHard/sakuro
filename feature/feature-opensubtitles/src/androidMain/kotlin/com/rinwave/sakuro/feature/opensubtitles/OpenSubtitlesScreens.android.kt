package com.rinwave.sakuro.feature.opensubtitles

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Captions
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroCard
import com.rinwave.sakuro.core.designsystem.SakuroChipGroup
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDialog
import com.rinwave.sakuro.core.designsystem.SakuroNotice
import com.rinwave.sakuro.core.designsystem.SakuroPickerRow
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSkeleton
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.SakuroTextField
import com.rinwave.sakuro.core.designsystem.SectionLabel
import com.rinwave.sakuro.core.network.OnlineSubtitle
import com.rinwave.sakuro.core.network.OpenSubtitlesFailure
import com.rinwave.sakuro.feature.opensubtitles.resources.Res
import com.rinwave.sakuro.feature.opensubtitles.resources.online_all
import com.rinwave.sakuro.feature.opensubtitles.resources.online_cached
import com.rinwave.sakuro.feature.opensubtitles.resources.online_connect
import com.rinwave.sakuro.feature.opensubtitles.resources.online_download_error
import com.rinwave.sakuro.feature.opensubtitles.resources.online_empty
import com.rinwave.sakuro.feature.opensubtitles.resources.online_hint
import com.rinwave.sakuro.feature.opensubtitles.resources.online_human
import com.rinwave.sakuro.feature.opensubtitles.resources.online_key_hint
import com.rinwave.sakuro.feature.opensubtitles.resources.online_loading
import com.rinwave.sakuro.feature.opensubtitles.resources.online_open
import com.rinwave.sakuro.feature.opensubtitles.resources.online_problem
import com.rinwave.sakuro.feature.opensubtitles.resources.online_query
import com.rinwave.sakuro.feature.opensubtitles.resources.online_results
import com.rinwave.sakuro.feature.opensubtitles.resources.online_sdh
import com.rinwave.sakuro.feature.opensubtitles.resources.online_settings
import com.rinwave.sakuro.feature.opensubtitles.resources.online_setup
import com.rinwave.sakuro.feature.opensubtitles.resources.online_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
public actual fun SubtitleSearchRow(search: SubtitleSearch) {
    val service by search.account.service.state.collectAsState()
    SakuroPickerRow(
        title = stringResource(Res.string.online_open),
        icon = Lucide.Search,
        color = SakuroColors.AccentLavender.copy(alpha = 0.14f),
        onClick = search::open,
    ) { Quota(service?.remaining) }
}

@Composable
public actual fun SubtitleSearchDialogs(search: SubtitleSearch) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(search) {
        search.attached.collect { haptic.performHapticFeedback(HapticFeedbackType.Confirm) }
    }
    val state by search.state.collectAsState()
    if (state.open) SearchDialog(search, state)
    SubtitleAccountDialog(search.account)
}

@Composable
private fun SearchDialog(search: SubtitleSearch, state: SubtitleSearch.State) {
    val account = search.account
    val loaded by account.service.state.collectAsState()
    val service = loaded ?: return
    val configured = service.configured
    val idle = state.running == null
    val focus = LocalFocusManager.current
    val form: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(SakuroSpacing.sm)) {
            if (configured) {
                SakuroTextField(
                    value = state.query,
                    onValueChange = search::setQuery,
                    label = stringResource(Res.string.online_query),
                    enabled = idle,
                )
                LanguagePicker(account.language(service), idle, search::selectLanguage)
                SakuroAction(stringResource(Res.string.online_title), idle && state.query.isNotBlank()) {
                    focus.clearFocus()
                    search.search()
                }
                Quota(service.remaining)
            } else {
                SakuroCard {
                    Text(stringResource(Res.string.online_connect), style = MaterialTheme.typography.titleMedium)
                    Note(stringResource(Res.string.online_key_hint))
                    SakuroAction(stringResource(Res.string.online_setup), idle, onClick = account::open)
                }
            }
            if (state.running == SubtitleSearch.Activity.DOWNLOAD) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(state.notice) {
        if (state.notice != null) list.animateScrollToItem(0)
    }
    val searching = state.running == SubtitleSearch.Activity.SEARCH
    SakuroDialog("OpenSubtitles", Lucide.Captions, search::close, compact = true, action = {
        if (configured) {
            IconButton(enabled = idle, onClick = account::open) {
                Icon(Lucide.Settings, stringResource(Res.string.online_settings), Modifier.size(SakuroSize.icon))
            }
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxWidth().animateContentSize()) {
            val remote = state.found.filterNot { result -> state.cached.any { it.id == result.id } }
            var filter by remember(state.found, state.cached) { mutableStateOf(Res.string.online_all) }
            val results = when (filter) {
                Res.string.online_human -> remote.filter { it.machine == false }
                Res.string.online_sdh -> remote.filter { it.sdh == true }
                Res.string.online_cached -> emptyList()
                else -> remote
            }
            val local = filter == Res.string.online_all || filter == Res.string.online_cached
            val hasContent = searching || state.notice != null || state.cached.isNotEmpty() ||
                state.found.isNotEmpty()
            val split = maxWidth >= 540.dp && hasContent
            Row(horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.md)) {
                if (split) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { form() }
                }
                LazyColumn(
                    Modifier.weight(1f),
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
                ) {
                    if (!split) item { form() }
                    state.notice?.let { notice ->
                        item { SearchNotice(notice, account::open, search::retry) }
                    }
                    if (searching) item { SakuroSkeleton(stringResource(Res.string.online_loading)) }
                    if (remote.isNotEmpty()) {
                        item { ResultFilters(remote, state.cached.isNotEmpty(), filter) { filter = it } }
                    }
                    if (local && state.cached.isNotEmpty()) {
                        item { SectionLabel(Res.string.online_cached) }
                        items(state.cached, key = { it.id }) { file ->
                            FileResult(file, true, idle) { search.download(file) }
                        }
                    }
                    if (results.isNotEmpty()) {
                        item {
                            Text(
                                stringResource(Res.string.online_results, results.size),
                                Modifier.padding(vertical = SakuroSpacing.xs),
                                color = SakuroColors.TextMuted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    items(results, key = { it.id }) { file ->
                        FileResult(file, false, idle, Modifier.animateItem()) { search.download(file) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultFilters(
    files: List<OnlineSubtitle>,
    cached: Boolean,
    selected: StringResource,
    select: (StringResource) -> Unit,
) {
    val options = buildList {
        add(Res.string.online_all)
        if (cached) add(Res.string.online_cached)
        if (files.any { it.machine == false }) add(Res.string.online_human)
        if (files.any { it.sdh == true }) add(Res.string.online_sdh)
    }
    if (options.size < 2) return
    SakuroChipGroup(options, selected, select, label = { stringResource(it) })
}

@Composable
private fun SearchNotice(notice: SubtitleSearch.Notice, settings: () -> Unit, retry: () -> Unit) {
    val failed = when (notice) {
        SubtitleSearch.Notice.NothingFound -> {
            SakuroNotice(
                icon = Lucide.Search,
                title = stringResource(Res.string.online_empty),
                message = stringResource(Res.string.online_hint),
                error = false,
            ) {}
            return
        }
        is SubtitleSearch.Notice.Failed -> notice
    }
    val download = failed.activity == SubtitleSearch.Activity.DOWNLOAD
    SakuroNotice(
        icon = Lucide.Captions,
        title = stringResource(if (download) Res.string.online_download_error else Res.string.online_problem),
        message = stringResource(failed.reason.label()),
        error = true,
    ) {
        when (failed.reason) {
            OpenSubtitlesFailure.DENIED -> TextButton(onClick = settings) {
                Text(stringResource(Res.string.online_settings))
            }
            OpenSubtitlesFailure.FAILED -> TextButton(onClick = retry) { Text(stringResource(SakuroStrings.retry)) }
            OpenSubtitlesFailure.LIMIT -> Unit
        }
    }
}

@Composable
private fun FileResult(
    file: OnlineSubtitle,
    cached: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    select: () -> Unit,
) {
    Surface(
        onClick = select,
        modifier = modifier,
        enabled = enabled,
        color = SakuroColors.SurfaceElevated,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(SakuroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            Icon(
                if (cached) Lucide.Folder else Lucide.Download,
                null,
                Modifier.size(SakuroSize.icon),
                tint = SakuroColors.AccentSakura,
            )
            Text(
                file.name ?: "SRT #${file.id}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

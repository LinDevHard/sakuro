package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkivanov.essenty.backhandler.BackCallback
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Captions
import com.composables.icons.lucide.ListVideo
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.X
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDismissArea
import com.rinwave.sakuro.core.designsystem.SakuroExpander
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.SettingSliderRow
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.designsystem.formatSigned
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.player.VideoQualityLabels
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.SharedStrings
import com.rinwave.sakuro.feature.player.gestures.MAX_ZOOM
import com.rinwave.sakuro.feature.player.gestures.fillScale
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.panel_appearance
import com.rinwave.sakuro.feature.player.resources.panel_audio
import com.rinwave.sakuro.feature.player.resources.panel_decoder
import com.rinwave.sakuro.feature.player.resources.panel_delay
import com.rinwave.sakuro.feature.player.resources.panel_diagnostics
import com.rinwave.sakuro.feature.player.resources.panel_duration
import com.rinwave.sakuro.feature.player.resources.panel_earlier
import com.rinwave.sakuro.feature.player.resources.panel_embedded
import com.rinwave.sakuro.feature.player.resources.panel_empty
import com.rinwave.sakuro.feature.player.resources.panel_engine
import com.rinwave.sakuro.feature.player.resources.panel_external
import com.rinwave.sakuro.feature.player.resources.panel_fill
import com.rinwave.sakuro.feature.player.resources.panel_fit
import com.rinwave.sakuro.feature.player.resources.panel_info
import com.rinwave.sakuro.feature.player.resources.panel_later
import com.rinwave.sakuro.feature.player.resources.panel_more
import com.rinwave.sakuro.feature.player.resources.panel_ms
import com.rinwave.sakuro.feature.player.resources.panel_scale
import com.rinwave.sakuro.feature.player.resources.panel_tools
import com.rinwave.sakuro.feature.player.resources.panel_upscale
import com.rinwave.sakuro.feature.player.resources.panel_video
import com.rinwave.sakuro.feature.player.resources.player_chapters
import com.rinwave.sakuro.feature.player.resources.player_live
import com.rinwave.sakuro.feature.player.resources.player_quality
import com.rinwave.sakuro.feature.player.resources.player_quality_auto
import com.rinwave.sakuro.feature.player.resources.player_quality_auto_hint
import com.rinwave.sakuro.feature.player.resources.player_quality_auto_playing
import com.rinwave.sakuro.feature.player.resources.player_stats_for_nerds
import com.rinwave.sakuro.feature.player.resources.player_subtitle_tracks
import com.rinwave.sakuro.feature.player.resources.player_subtitles_off
import com.rinwave.sakuro.feature.player.resources.player_subtitles_open_file
import com.rinwave.sakuro.feature.player.resources.player_tracks
import com.rinwave.sakuro.feature.player.resources.session_diagnostics
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class PlaybackCategory(val title: StringResource, val icon: ImageVector) {
    VIDEO(Res.string.panel_video, Lucide.Monitor),
    AUDIO(Res.string.panel_audio, Lucide.AudioLines),
    SUBTITLES(Res.string.player_subtitle_tracks, Lucide.Captions),
    UPSCALE(Res.string.panel_upscale, Lucide.Sparkles),
    CHAPTERS(Res.string.player_chapters, Lucide.ListVideo),
    MORE(Res.string.panel_more, Lucide.Settings),
    ;

    fun availableFor(state: PlayerState): PlaybackCategory =
        if (this == CHAPTERS && state.chapters.isEmpty()) VIDEO else this
}

@Composable
internal fun PlaybackPanel(
    ambient: State<Color>,
    panelModifier: Modifier,
    component: PlayerComponent,
    state: PlayerState,
    stats: DebugStats,
    category: PlaybackCategory,
    onCategory: (PlaybackCategory) -> Unit,
    audioDelayMs: Int,
    subtitleDelayMs: Int,
    presetId: String,
    presetName: String,
    compare: CompareControl?,
    onDiagnostics: () -> Unit,
    onShowShortcuts: () -> Unit,
    scale: Float,
    viewport: IntSize,
    onScale: (Float) -> Unit,
    onExternalSubtitleClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    DisposableEffect(component) {
        val callback = BackCallback { onDismiss() }
        component.backHandler.register(callback)
        onDispose { component.backHandler.unregister(callback) }
    }
    SakuroDismissArea(onDismiss, Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)))
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth >= 560.dp && maxWidth > maxHeight
        val margin = if (wide) SakuroSpacing.xs else 0.dp
        val panel = MaterialTheme.shapes.extraLarge
        val shape = if (wide) panel else panel.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
        Surface(
            modifier = panelModifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter)
                .padding(margin).widthIn(max = 642.dp).fillMaxWidth()
                .height(minOf(554.dp, maxHeight - margin * 2)),
            shape = shape,
            color = Color.Transparent,
            contentColor = SakuroColors.TextPrimary,
            border = BorderStroke(SakuroSize.hairline, Color.White.copy(alpha = 0.1f)),
        ) {
            Column(
                Modifier.drawWithCache {
                    val tint = ambient.value
                    val gradient = Brush.linearGradient(
                        listOf(
                            ambientSurface(SakuroColors.SurfaceElevated, tint, 0.60f).copy(alpha = 0.78f),
                            ambientSurface(SakuroColors.Surface, tint, 0.32f).copy(alpha = 0.86f),
                        ),
                    )
                    onDrawBehind { drawRect(gradient) }
                },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = SakuroSpacing.lg, end = SakuroSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(Res.string.player_tracks),
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        color = SakuroColors.TextPrimary,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Lucide.X,
                            stringResource(SakuroStrings.close),
                            Modifier.size(SakuroSize.toolbarIcon),
                            tint = SakuroColors.TextMuted,
                        )
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                val tabs = @Composable {
                    CategoryTabs(wide, category, state, presetName, onCategory)
                }
                if (!wide) tabs()
                Row(Modifier.weight(1f)) {
                    if (wide) {
                        tabs()
                        VerticalDivider(color = Color.White.copy(alpha = 0.08f))
                    }
                    AnimatedContent(
                        targetState = category,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        transitionSpec = {
                            val direction = targetState.compareTo(initialState)
                            (fadeIn(tween(190)) + slideInVertically(tween(200)) { direction * it / 18 })
                                .togetherWith(fadeOut(tween(110)))
                        },
                    ) { page ->
                        Column(Modifier.fillMaxSize().padding(horizontal = SakuroSpacing.md)) {
                            Column(
                                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                    .padding(vertical = SakuroSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xxs),
                            ) {
                                when (page) {
                                    PlaybackCategory.VIDEO -> VideoOptions(state, component, viewport, scale, onScale)
                                    PlaybackCategory.AUDIO -> TrackRows(state, TrackType.AUDIO, component::selectTrack)
                                    PlaybackCategory.SUBTITLES -> {
                                        SakuroAction(
                                            title = stringResource(Res.string.player_subtitles_open_file),
                                            icon = Lucide.Plus,
                                            onClick = onExternalSubtitleClick,
                                        )
                                        OnlineSubtitles(component)
                                        TrackRows(state, TrackType.SUBTITLE, component::selectTrack)
                                        if (component.activeEngineType == EngineType.MEDIA3) {
                                            SubtitleAppearance(component)
                                        }
                                    }
                                    PlaybackCategory.UPSCALE -> PresetOptions(
                                        component, presetId, compare, upscaleGainLabel(stats),
                                    )
                                    PlaybackCategory.CHAPTERS -> ChapterOptions(state.chapters, state.positionMs) {
                                        component.engine.seekTo(it.startMs)
                                        onDismiss()
                                    }
                                    PlaybackCategory.MORE -> {
                                        SectionLabel(Res.string.panel_tools)
                                        PlaybackTools(component, onDismiss, onShowShortcuts)
                                        SectionLabel(Res.string.panel_info)
                                        PlaybackInfo(state, stats, component, onDiagnostics)
                                    }
                                }
                            }
                            if (page == PlaybackCategory.AUDIO && state.tracks.any { it.type == TrackType.AUDIO }) {
                                DelayControls(
                                    value = audioDelayMs,
                                    step = SakuroSettings.AUDIO_DELAY_STEP_MS,
                                    max = SakuroSettings.MAX_AUDIO_DELAY_MS,
                                    change = component::setAudioDelay,
                                )
                            }
                            if (page == PlaybackCategory.SUBTITLES &&
                                state.tracks.any { it.type == TrackType.SUBTITLE && it.selected }
                            ) {
                                DelayControls(
                                    value = subtitleDelayMs,
                                    step = SubtitlePreferences.DELAY_STEP_MS.toInt(),
                                    max = SubtitlePreferences.MAX_DELAY_MS.toInt(),
                                    change = component::setSubtitleDelay,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CategoryTabs(
    wide: Boolean,
    category: PlaybackCategory,
    state: PlayerState,
    presetName: String,
    onCategory: (PlaybackCategory) -> Unit,
) {
    val tabs = PlaybackCategory.entries.filter { it.availableFor(state) == it }
    val index = tabs.indexOf(category)
    val scroll = rememberScrollState()
    // The text part grows with the font size; at the default size the tabs are 48 and 56 dp high.
    val density = LocalDensity.current
    val height = with(density) { if (wide) 12.dp + 36.sp.toDp() else 40.dp + 16.sp.toDp() }
    BoxWithConstraints(if (wide) Modifier.width(WideTabWidth + SakuroSpacing.xs * 2) else Modifier.fillMaxWidth()) {
        val widths = if (wide) {
            tabs.map { WideTabWidth }
        } else {
            fitTabs(tabs.map { compactTabWidth(it) }, maxWidth - SakuroSpacing.xs * 2)
        }
        val extents = if (wide) tabs.map { height } else widths
        val start = extents.take(index).fold(0.dp) { sum, extent -> sum + extent }
        LaunchedEffect(start, extents, scroll.viewportSize) {
            if (scroll.viewportSize > 0) {
                val center = with(density) { (SakuroSpacing.xs + start + extents[index] / 2).roundToPx() }
                scroll.animateScrollTo((center - scroll.viewportSize / 2).coerceAtLeast(0))
            }
        }
        val scrolling = if (wide) Modifier.verticalScroll(scroll) else Modifier.horizontalScroll(scroll)
        val padding = Modifier.padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xxs)
        Box(Modifier.scrollFade(scroll, vertical = wide).then(scrolling).then(padding)) {
            TabStrip(wide, tabs, index, widths, height, start, state, presetName, onCategory)
        }
    }
}

private val WideTabWidth = 184.dp

/** Icon over label: as wide as the label needs, but never narrower than a touch target. */
@Composable
private fun compactTabWidth(tab: PlaybackCategory): Dp {
    val label = rememberTextMeasurer().measure(
        stringResource(tab.title), MaterialTheme.typography.labelSmall, maxLines = 1,
    )
    return with(LocalDensity.current) { maxOf(label.size.width.toDp() + SakuroSpacing.xs * 2, SakuroSize.touchTarget) }
}

/** Shares the room left in [available] between the tabs; tabs that do not fit keep their width and scroll. */
internal fun fitTabs(natural: List<Dp>, available: Dp): List<Dp> {
    val spare = available - natural.fold(0.dp) { sum, width -> sum + width }
    return if (spare > 0.dp) natural.map { it + spare / natural.size } else natural
}

/**
 * Fades the edges that hide more content, so that a scrolling row does not look complete. The
 * fade grows with the hidden length: a pixel of rounding must not dim a row that fits.
 */
private fun Modifier.scrollFade(scroll: ScrollState, vertical: Boolean): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val length = if (vertical) size.height else size.width
        val fade = (ScrollFade.toPx() / length).coerceAtMost(0.5f)
        val hiddenAfter = scroll.maxValue - scroll.value
        drawRect(
            Brush.linearGradient(
                0f to Color.Black.copy(alpha = edgeAlpha(scroll.value, ScrollFade.toPx())),
                fade to Color.Black,
                1f - fade to Color.Black,
                1f to Color.Black.copy(alpha = edgeAlpha(hiddenAfter, ScrollFade.toPx())),
                start = Offset.Zero,
                end = if (vertical) Offset(0f, size.height) else Offset(size.width, 0f),
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** Opacity of an edge with [hidden] pixels of content behind it. */
internal fun edgeAlpha(hidden: Int, fade: Float): Float = 1f - (hidden / fade).coerceIn(0f, 1f)

private val ScrollFade = 48.dp

@Composable
private fun TabStrip(
    wide: Boolean,
    tabs: List<PlaybackCategory>,
    index: Int,
    widths: List<Dp>,
    height: Dp,
    start: Dp,
    state: PlayerState,
    presetName: String,
    onCategory: (PlaybackCategory) -> Unit,
) {
    Box {
        val position by animateDpAsState(start, tween(SakuroMotion.PanelMillis))
        val indicatorWidth by animateDpAsState(widths[index], tween(SakuroMotion.PanelMillis))
        val shape = MaterialTheme.shapes.medium
        val haptic = LocalHapticFeedback.current
        Box(
            Modifier.offset(
                x = if (wide) 0.dp else position,
                y = if (wide) position else 0.dp,
            ).size(indicatorWidth, height).background(SakuroColors.AccentSakura.copy(alpha = 0.14f), shape)
                .border(SakuroSize.hairline, SakuroColors.AccentSakura.copy(alpha = 0.22f), shape),
        )
        val buttons = @Composable {
            tabs.forEachIndexed { i, tab ->
                val active = i == index
                val tint = if (active) SakuroColors.AccentSakura else SakuroColors.TextPrimary
                val item = Modifier.size(widths[i], height).clip(shape)
                    .selectable(active, role = Role.Tab) {
                        if (!active) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onCategory(tab)
                    }
                val icon = @Composable { Icon(tab.icon, null, Modifier.size(SakuroSize.icon), tint = tint) }
                val title = @Composable {
                    Text(
                        stringResource(tab.title),
                        color = tint,
                        style = if (wide) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (wide) {
                    Row(item.padding(horizontal = SakuroSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        icon()
                        Column(Modifier.padding(start = SakuroSpacing.sm)) {
                            title()
                            Caption(tab.summary(state, presetName))
                        }
                    }
                } else {
                    Column(item, Arrangement.Center, Alignment.CenterHorizontally) {
                        icon()
                        title()
                    }
                }
            }
        }
        if (wide) Column { buttons() } else Row { buttons() }
    }
}

@Composable
private fun PlaybackCategory.summary(state: PlayerState, presetName: String): String {
    fun current(type: TrackType): String? {
        val track = state.tracks.firstOrNull { it.type == type && it.selected } ?: return null
        return track.label.ifBlank { track.badge() ?: "—" }
    }
    return when (this) {
        PlaybackCategory.VIDEO -> state.resolution() ?: current(TrackType.VIDEO)
        PlaybackCategory.AUDIO -> current(TrackType.AUDIO)
        PlaybackCategory.SUBTITLES -> current(TrackType.SUBTITLE) ?: stringResource(Res.string.player_subtitles_off)
        PlaybackCategory.UPSCALE -> presetName
        PlaybackCategory.CHAPTERS -> {
            val chapter = Chapters.indexAt(state.chapters, state.positionMs)
            state.chapters.getOrNull(chapter)?.displayTitle(chapter)
        }
        PlaybackCategory.MORE -> null
    }.orEmpty()
}

private fun PlayerState.resolution(): String? =
    if (videoWidth > 0 && videoHeight > 0) "$videoWidth × $videoHeight" else null

@Composable
private fun VideoOptions(
    state: PlayerState,
    component: PlayerComponent,
    viewport: IntSize,
    scale: Float,
    onScale: (Float) -> Unit,
) {
    if (!state.isLive) SpeedOptions(state.speed, component.engine::setSpeed)
    if (state.videoQualities.isNotEmpty()) {
        SectionLabel(Res.string.player_quality)
        val playing = state.videoQualities.firstOrNull { it.id == state.playingQualityId }
        val hint = playing?.let { stringResource(Res.string.player_quality_auto_playing, it.label) }
            ?: stringResource(Res.string.player_quality_auto_hint)
        SakuroChoice(stringResource(Res.string.player_quality_auto), state.selectedQualityId == null, hint) {
            component.selectVideoQuality(null)
        }
        state.videoQualities.forEach { quality ->
            val bitrate = VideoQualityLabels.bitrateText(quality.bitrate)
            SakuroChoice(quality.label, quality.id == state.selectedQualityId, bitrate, qualityBadge(quality)) {
                component.selectVideoQuality(quality.id)
            }
        }
    } else {
        TrackRows(state, TrackType.VIDEO, component::selectTrack)
    }
    SectionLabel(Res.string.panel_scale)
    val fill = fillScale(viewport, IntSize(state.videoWidth, state.videoHeight))
    SakuroChoice(stringResource(Res.string.panel_fit), scale == 1f) { onScale(1f) }
    if (fill > 1.01f && fill <= MAX_ZOOM) {
        SakuroChoice(stringResource(Res.string.panel_fill), scale == fill) { onScale(fill) }
    }
    if (fill != 2f) SakuroChoice("2×", scale == 2f) { onScale(2f) }
}

@Composable
private fun TrackRows(state: PlayerState, type: TrackType, select: (TrackSelection) -> Unit) {
    val tracks = state.tracks.filter { it.type == type }
    if (type == TrackType.SUBTITLE) {
        SakuroChoice(stringResource(Res.string.player_subtitles_off), tracks.none { it.selected }) {
            select(TrackSelection(null, type))
        }
    }
    if (tracks.isEmpty() && type != TrackType.SUBTITLE) Caption(stringResource(Res.string.panel_empty))
    tracks.sortedByDescending { it.external }.groupBy { it.external }.forEach { (external, group) ->
        if (type == TrackType.SUBTITLE) {
            SectionLabel(if (external) Res.string.panel_external else Res.string.panel_embedded)
        }
        group.forEachIndexed { index, track ->
            val name = when (type) {
                TrackType.AUDIO -> Res.string.panel_audio
                TrackType.SUBTITLE -> Res.string.player_subtitle_tracks
                TrackType.VIDEO -> Res.string.panel_video
            }
            val fallback = stringResource(name)
            val label = track.label.ifBlank { "$fallback ${index + 1}" }
            val details = listOfNotNull(
                track.language?.takeIf { track.external && it != "und" && it != label },
                track.channels?.let { "${it}ch" },
            ).joinToString(" · ")
            SakuroChoice(label, track.selected, details, track.badge()) { select(TrackSelection(track.id, type)) }
        }
    }
}

internal fun TrackInfo.badge(): String? = when (val value = codec?.lowercase()) {
    "subrip" -> "SRT"
    "ssa" -> if (label.endsWith(".ass", ignoreCase = true)) "ASS" else "SSA"
    "mp4a-latm" -> "AAC"
    else -> value?.uppercase()?.takeIf { it.length in 1..8 }
}

@Composable
internal fun SectionLabel(label: StringResource) {
    Text(
        stringResource(label).uppercase(),
        Modifier.padding(start = SakuroSpacing.sm, top = SakuroSpacing.xs, bottom = SakuroSpacing.xxs)
            .semantics { heading() },
        style = MaterialTheme.typography.labelSmall,
        color = SakuroColors.TextMuted,
    )
}

@Composable
private fun Caption(value: String, lines: Int = 1) {
    if (value.isNotBlank()) {
        Text(
            value,
            color = SakuroColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DelayControls(value: Int, step: Int, max: Int, change: (Int) -> Unit) {
    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
    Row(Modifier.fillMaxWidth().padding(vertical = SakuroSpacing.xxs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.panel_delay),
            Modifier.weight(1f),
            color = SakuroColors.TextPrimary,
            style = MaterialTheme.typography.labelLarge,
        )
        IconButton(onClick = { change(value - step) }, enabled = value > -max) {
            Icon(Lucide.Minus, stringResource(Res.string.panel_earlier))
        }
        val reset = stringResource(SakuroStrings.reset)
        TextButton(onClick = { change(0) }, modifier = Modifier.semantics { onClick(label = reset, action = null) }) {
            Text(stringResource(Res.string.panel_ms, formatSigned(value)), color = SakuroColors.AccentSakura)
        }
        IconButton(onClick = { change(value + step) }, enabled = value < max) {
            Icon(Lucide.Plus, stringResource(Res.string.panel_later))
        }
    }
}

@Composable
private fun PlaybackInfo(
    state: PlayerState,
    stats: DebugStats,
    component: PlayerComponent,
    onDiagnostics: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val duration = if (state.isLive) {
        stringResource(Res.string.player_live)
    } else {
        state.durationMs.takeIf { it > 0 }?.let { formatTime(it) }
    }
    InfoRows(
        Res.string.panel_video to (state.resolution() ?: stats.sourceResolution),
        Res.string.panel_duration to duration,
    )
    SakuroExpander(stringResource(Res.string.panel_diagnostics), expanded) { expanded = it }
    if (expanded) {
        InfoRows(
            Res.string.panel_video to listOfNotNull(
                stats.videoCodec,
                stats.videoFps?.takeIf { it > 0 }?.let { "$it FPS" },
            ).joinToString(" · "),
            Res.string.panel_audio to stats.audioCodec,
            Res.string.panel_engine to stats.engine,
            Res.string.panel_decoder to stats.videoDecoder,
        )
        Diagnostics(component, onDiagnostics)
    }
}

@Composable
private fun InfoRows(vararg rows: Pair<StringResource, String?>) {
    rows.forEach { (label, value) ->
        if (!value.isNullOrBlank()) {
            Row(
                Modifier.fillMaxWidth().padding(SakuroSpacing.sm),
                Arrangement.spacedBy(SakuroSpacing.sm),
            ) {
                Caption(stringResource(label))
                Text(value, Modifier.weight(1f), color = SakuroColors.TextPrimary, textAlign = TextAlign.End)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }
    }
}

@Composable
private fun Diagnostics(component: PlayerComponent, onDiagnostics: () -> Unit) {
    val enabled by component.debugOverlay.collectAsState()
    SettingSwitchRow(
        title = stringResource(Res.string.player_stats_for_nerds),
        subtitle = null,
        checked = enabled,
        onCheckedChange = { component.toggleDebugOverlay() },
    )
    TextButton(onClick = onDiagnostics) { Text(stringResource(Res.string.session_diagnostics)) }
}

@Composable
private fun SubtitleAppearance(component: PlayerComponent) {
    var expanded by remember { mutableStateOf(false) }
    SakuroExpander(stringResource(Res.string.panel_appearance), expanded) { expanded = it }
    if (!expanded) return
    val value by component.subtitlePreferences.collectAsState()
    SettingSliderRow(
        title = stringResource(SharedStrings.subtitleFontSize),
        valueText = "${value.fontSizeSp.toInt()} sp",
        value = value.fontSizeSp,
        valueRange = 12f..48f,
        steps = 35,
        enabled = true,
        onValueChange = { component.setSubtitleAppearance(value.copy(fontSizeSp = it)) },
    )
    SettingSwitchRow(
        title = stringResource(SharedStrings.subtitleBackground),
        subtitle = null,
        checked = value.backgroundEnabled,
        onCheckedChange = { component.setSubtitleAppearance(value.copy(backgroundEnabled = it)) },
    )
    SettingSliderRow(
        title = stringResource(SharedStrings.subtitlePosition),
        valueText = "${(value.bottomPaddingFraction * 100).toInt()}%",
        value = value.bottomPaddingFraction,
        valueRange = 0f..0.4f,
        steps = 19,
        enabled = true,
        onValueChange = { component.setSubtitleAppearance(value.copy(bottomPaddingFraction = it)) },
    )
}

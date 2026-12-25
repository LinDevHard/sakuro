package com.rinwave.sakuro.feature.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Columns2
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.rinwave.sakuro.core.designsystem.EclipseLoader
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SkipSegments
import com.rinwave.sakuro.core.ui.playbackTitle
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.feature.player.controls.PlayPauseButton
import com.rinwave.sakuro.feature.player.controls.SakuroSeekBar
import com.rinwave.sakuro.feature.player.controls.SkipButton
import com.rinwave.sakuro.feature.player.controls.SkipOpeningJumpChip
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.panel_compare
import com.rinwave.sakuro.feature.player.resources.panel_compare_exit
import com.rinwave.sakuro.feature.player.resources.panel_hold
import com.rinwave.sakuro.feature.player.resources.panel_upscale
import com.rinwave.sakuro.feature.player.resources.player_compare_show_original
import com.rinwave.sakuro.feature.player.resources.player_lock
import com.rinwave.sakuro.feature.player.resources.player_screenshot
import com.rinwave.sakuro.feature.player.resources.player_seek_back
import com.rinwave.sakuro.feature.player.resources.player_seek_forward
import com.rinwave.sakuro.feature.player.resources.player_tracks
import com.rinwave.sakuro.feature.player.resources.session_next
import com.rinwave.sakuro.feature.player.resources.session_previous
import com.rinwave.sakuro.feature.player.resources.time_duration
import com.rinwave.sakuro.feature.player.resources.time_remaining
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** Shorter clips (trailers, music videos) have no opening to skip. */
private const val SKIP_JUMP_MIN_DURATION_MS = 10 * 60_000L

@Composable
internal fun PlayerControls(
    showLoader: Boolean,
    ambient: State<Color>,
    component: PlayerComponent,
    onOpenPanel: (PlaybackCategory?) -> Unit,
    onScreenshotClick: (() -> Unit)?,
    onLockClick: (() -> Unit)?,
    onScrubbingChanged: (Boolean) -> Unit,
    showRemaining: Boolean,
    onToggleTime: () -> Unit,
    upscaleActive: Boolean,
    compare: CompareControl?,
    modifier: Modifier = Modifier,
    transportFocus: FocusRequester,
    requestTransportFocus: Boolean,
    onTransportFocused: () -> Unit,
) {
    val state by component.engine.state.collectAsState()
    val seekStepSec = component.settings.seekStepSec.collectAsState().value
    // While the seek bar is dragged, the time and chapter follow the finger.
    var scrubPositionMs by remember { mutableStateOf<Long?>(null) }
    var originMs by remember { mutableStateOf(0L) }
    val shownPositionMs = scrubPositionMs ?: state.positionMs
    Box(modifier.fillMaxSize()) {
        EdgeGradients(ambient)
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            // Top bar: keep frequent actions within reach.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.xs, vertical = SakuroSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = component::onBack) {
                    Icon(Lucide.ChevronLeft, stringResource(SakuroStrings.back), tint = SakuroColors.TextPrimary)
                }
                Text(
                    text = remember(component.media.title) { playbackTitle(component.media.title) },
                    style = MaterialTheme.typography.titleSmall,
                    color = SakuroColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onLockClick != null) {
                    IconButton(onClick = onLockClick) {
                        Icon(
                            Lucide.Lock,
                            stringResource(Res.string.player_lock),
                            tint = SakuroColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (onScreenshotClick != null) {
                    IconButton(onClick = onScreenshotClick) {
                        Icon(
                            Lucide.Camera,
                            stringResource(Res.string.player_screenshot),
                            tint = SakuroColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(onClick = { onOpenPanel(PlaybackCategory.UPSCALE) }) {
                    Icon(
                        Lucide.Sparkles,
                        stringResource(Res.string.panel_upscale),
                        tint = if (upscaleActive) SakuroColors.AccentSakura else SakuroColors.TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = { onOpenPanel(null) }) {
                    Icon(
                        Lucide.SlidersHorizontal,
                        stringResource(Res.string.player_tracks),
                        tint = SakuroColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Center transport controls; previous/next appear for files in a known folder.
            val previousVideo by component.queue.previousVideo.collectAsState()
            val nextVideo by component.queue.nextVideo.collectAsState()
            val hasQueue = previousVideo != null || nextVideo != null
            val chromeAlpha by animateFloatAsState(if (scrubPositionMs == null) 1f else 0f, tween(140))
            Row(
                Modifier.fillMaxWidth().alpha(chromeAlpha),
                horizontalArrangement = Arrangement.spacedBy(
                    if (hasQueue) 12.dp else 32.dp,
                    Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (previousVideo != null) {
                    SkipButton(
                        ambient = ambient,
                        icon = Lucide.SkipBack,
                        contentDescription = stringResource(Res.string.session_previous),
                        onClick = component.queue::playPrevious,
                    )
                } else if (hasQueue) {
                    Spacer(Modifier.size(48.dp))
                }
                if (state.canSeek()) {
                    SkipButton(
                        ambient = ambient,
                        icon = Lucide.RotateCcw,
                        contentDescription = stringResource(Res.string.player_seek_back, seekStepSec),
                        onClick = { component.seekBySeconds(-seekStepSec) },
                    )
                }
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    val buffering = state.status == PlaybackStatus.BUFFERING
                    var lastPlaying by remember { mutableStateOf(state.isPlaying) }
                    if (!buffering) SideEffect { lastPlaying = state.isPlaying }
                    if (showLoader) {
                        EclipseLoader(size = 60.dp)
                    } else {
                        LaunchedEffect(requestTransportFocus) {
                            if (requestTransportFocus && transportFocus.requestFocus()) onTransportFocused()
                        }
                        PlayPauseButton(
                            ambient = ambient,
                            isPlaying = if (buffering) lastPlaying else state.isPlaying,
                            modifier = Modifier.focusRequester(transportFocus),
                            onClick = { if (state.isPlaying) component.engine.pause() else component.engine.play() },
                        )
                    }
                }
                if (state.canSeek()) {
                    SkipButton(
                        ambient = ambient,
                        icon = Lucide.RotateCw,
                        contentDescription = stringResource(Res.string.player_seek_forward, seekStepSec),
                        onClick = { component.seekBySeconds(seekStepSec) },
                    )
                }
                if (nextVideo != null) {
                    SkipButton(
                        ambient = ambient,
                        icon = Lucide.SkipForward,
                        contentDescription = stringResource(Res.string.session_next),
                        onClick = component.queue::playNext,
                    )
                } else if (hasQueue) {
                    Spacer(Modifier.size(48.dp))
                }
            }

            Spacer(Modifier.weight(1f))

            // Bottom bar: progress and time.
            Column(Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md).padding(top = SakuroSpacing.xs)) {
                // Live: the bar spans the DVR window when there is one; no window — no bar.
                // Without OP/ED chapters, "+85 s" stands in for "Skip opening" on episode-length files
                // (never next to a skip button, which sits in the same corner).
                val segments = remember(state.chapters, state.durationMs) {
                    SkipSegments.all(state.chapters, state.durationMs)
                }
                val canSkipOpening = !state.isLive && state.durationMs >= SKIP_JUMP_MIN_DURATION_MS
                val showJump = state.canSeek() && canSkipOpening &&
                    segments.isEmpty()
                if (compare != null || showJump) {
                    Row(
                        Modifier.fillMaxWidth().alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (compare != null) CompareButton(compare, gain = null, compact = true)
                        Spacer(Modifier.weight(1f))
                        if (showJump) SkipOpeningJumpChip(onClick = component::skipOpeningLength)
                    }
                }
                if (state.canSeek()) {
                    Box(Modifier.fillMaxWidth()) {
                        SakuroSeekBar(
                            positionMs = state.positionMs,
                            durationMs = state.durationMs,
                            bufferedMs = state.bufferedMs,
                            onSeek = component.engine::seekTo,
                            keyStepMs = seekStepSec * 1_000L,
                            onScrub = { scrubPositionMs = it },
                            onScrubbingChanged = { active ->
                                if (active) originMs = state.positionMs else scrubPositionMs = null
                                onScrubbingChanged(active)
                            },
                            chapterStartsMs = remember(state.chapters) { state.chapters.map { it.startMs } },
                            segments = segments,
                        )
                        TimelinePreview(
                            uri = component.media.uri.takeUnless { component.isStreamed || state.isLive },
                            positionMs = scrubPositionMs,
                            originMs = originMs,
                            durationMs = state.durationMs,
                            chapters = state.chapters,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (state.isLive) {
                        LiveBadge(behindMs = state.liveBehindMs, onGoLive = component::seekToLiveEdge)
                        Spacer(Modifier.weight(1f))
                        val windowStart = state.liveWindowStartEpochMs
                        when {
                            // Streams with a program clock: show the wall-clock time being watched.
                            windowStart != null -> TimeText(formatWallClock(windowStart + state.positionMs))
                            state.isSeekable && state.durationMs > 0 -> TimeText(formatTime(state.durationMs))
                        }
                    } else {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            TimeText(formatTime(shownPositionMs))
                            if (abs(state.speed - 1f) >= 0.01f) {
                                Text(
                                    formatPlaybackSpeed(state.speed),
                                    Modifier.clickable { onOpenPanel(PlaybackCategory.VIDEO) }.touchHeight()
                                        .padding(horizontal = SakuroSpacing.xs),
                                    color = SakuroColors.AccentSakura,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        val chapterIndex = Chapters.indexAt(state.chapters, shownPositionMs)
                        if (state.chapters.isEmpty()) {
                            Spacer(Modifier.weight(1.2f))
                        } else {
                            Text(
                                text = state.chapters.getOrNull(chapterIndex)?.displayTitle(chapterIndex).orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = SakuroColors.TextMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1.2f)
                                    .clickable { onOpenPanel(PlaybackCategory.CHAPTERS) }
                                    .touchHeight().padding(horizontal = SakuroSpacing.xxs),
                            )
                        }
                        val action = if (showRemaining) Res.string.time_duration else Res.string.time_remaining
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            TimeText(
                                durationLabel(state.durationMs, shownPositionMs, showRemaining),
                                Modifier.clickable(
                                    enabled = state.durationMs > 0,
                                    onClickLabel = stringResource(action),
                                    onClick = onToggleTime,
                                ).touchHeight().padding(horizontal = SakuroSpacing.xxs),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A full-height touch target for a line of text, which stays centered in it. */
private fun Modifier.touchHeight(): Modifier = heightIn(min = SakuroSize.touchTarget).wrapContentHeight()

@Composable
private fun TimeText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
        fontSize = 12.sp,
        color = SakuroColors.TextPrimary,
    )
}

/**
 * The preset behind an engine profile id: a live shader, then user presets, so a custom chain
 * is not "Off".
 */
internal fun activePresetOf(presets: List<UpscaleProfile>, live: LiveShader?, profileId: String?): UpscaleProfile =
    live?.toProfile()?.takeIf { it.id == profileId }
        ?: presets.firstOrNull { it.id == profileId }
        ?: BuiltInPresets.byId(profileId)
        ?: BuiltInPresets.OFF

/** State and callbacks of the before/after button. */
internal class CompareControl(
    val splitActive: Boolean,
    val onToggleSplit: () -> Unit,
    /** The original while the button is held. */
    val onHoldOriginal: (Boolean) -> Unit,
    /** The original until the comparison ends, for a screen reader, whose long press has no release. */
    val onShowOriginal: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompareButton(control: CompareControl, gain: String?, compact: Boolean = false) {
    val currentControl by rememberUpdatedState(control)
    val showOriginal = stringResource(Res.string.player_compare_show_original)
    val label = if (control.splitActive) Res.string.panel_compare_exit else Res.string.panel_compare
    val modifier = if (compact) Modifier else Modifier.fillMaxWidth()
    val interactions = remember { MutableInteractionSource() }
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            if (it is PressInteraction.Release || it is PressInteraction.Cancel) currentControl.onHoldOriginal(false)
        }
    }
    DisposableEffect(Unit) { onDispose { currentControl.onHoldOriginal(false) } }
    Row(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(
                if (control.splitActive) {
                    SakuroColors.GlowMagenta.copy(alpha = 0.35f)
                } else {
                    SakuroColors.SurfaceElevated.copy(alpha = 0.88f)
                },
            )
            .semantics {
                onLongClick(showOriginal) {
                    currentControl.onShowOriginal()
                    true
                }
            }
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClick = { currentControl.onHoldOriginal(true) },
                onClick = { currentControl.onToggleSplit() },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Lucide.Columns2,
            null,
            tint = SakuroColors.AccentSakura,
            modifier = Modifier.padding(14.dp).size(20.dp),
        )
        Column(Modifier.padding(end = SakuroSpacing.sm, top = SakuroSpacing.xs, bottom = SakuroSpacing.xs)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = SakuroColors.TextPrimary)
            if (!compact) {
                Text(
                    stringResource(Res.string.panel_hold),
                    style = MaterialTheme.typography.bodySmall,
                    color = SakuroColors.TextMuted,
                )
            }
            if (gain != null) Text(gain, color = SakuroColors.AccentSakura)
        }
    }
}

internal fun PlayerState.canSeek(): Boolean = isSeekable && (!isLive || durationMs > 0)

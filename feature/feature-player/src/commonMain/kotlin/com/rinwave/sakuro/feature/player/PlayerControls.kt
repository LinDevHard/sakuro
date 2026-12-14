package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Columns2
import com.composables.icons.lucide.ListVideo
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Volume2
import com.rinwave.sakuro.core.designsystem.EclipseLoader
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SkipSegments
import com.rinwave.sakuro.core.ui.displayName
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.feature.player.controls.PlayPauseButton
import com.rinwave.sakuro.feature.player.controls.SakuroSeekBar
import com.rinwave.sakuro.feature.player.controls.SkipButton
import com.rinwave.sakuro.feature.player.controls.SkipOpeningJumpChip
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.action_back
import com.rinwave.sakuro.feature.player.resources.player_chapters
import com.rinwave.sakuro.feature.player.resources.player_compare
import com.rinwave.sakuro.feature.player.resources.player_lock
import com.rinwave.sakuro.feature.player.resources.player_screenshot
import com.rinwave.sakuro.feature.player.resources.player_seek_back
import com.rinwave.sakuro.feature.player.resources.player_seek_forward
import com.rinwave.sakuro.feature.player.resources.player_stats_for_nerds
import com.rinwave.sakuro.feature.player.resources.player_tracks
import com.rinwave.sakuro.feature.player.resources.session_next
import com.rinwave.sakuro.feature.player.resources.session_previous
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** Shorter clips (trailers, music videos) have no opening to skip. */
private const val SKIP_JUMP_MIN_DURATION_MS = 10 * 60_000L

/** Widest the preset chip in the top bar may grow before its name is shortened. */
private val PresetChipMaxWidth = 220.dp

@Composable
internal fun PlayerControls(
    component: PlayerComponent,
    onToolsClick: () -> Unit,
    onPresetClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onTracksClick: () -> Unit,
    onChaptersClick: () -> Unit,
    onScreenshotClick: (() -> Unit)?,
    /** Resolution gain of the running chain, e.g. "480p→1440p"; null hides it. */
    upscaleGain: String?,
    onLockClick: (() -> Unit)?,
    /** Before/after: tap toggles the split, a hold shows the original; null hides the button. */
    compare: CompareControl? = null,
    modifier: Modifier = Modifier,
    transportFocus: FocusRequester,
    requestTransportFocus: Boolean,
    onTransportFocused: () -> Unit,
) {
    val state by component.engine.state.collectAsState()
    val seekStepSec = component.seekStepSec.collectAsState().value
    // While the seek bar is dragged, the time and chapter follow the finger.
    var scrubPositionMs by remember { mutableStateOf<Long?>(null) }
    val shownPositionMs = scrubPositionMs ?: state.positionMs
    val presets by component.presets.collectAsState()
    // User presets are looked up too — a custom chain must not read as "Off".
    val liveShader by component.liveShader.collectAsState()
    val activePreset = activePresetOf(presets, liveShader, state.activeUpscaleProfileId)
    val upscaleActive = activePreset.isEnabled

    Box(modifier.fillMaxSize()) {
        // Gradient scrims keep the frame center bright.
        Box(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(SakuroColors.Background.copy(alpha = 0.82f), Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, SakuroColors.Background.copy(alpha = 0.88f)),
                    ),
                ),
        )
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            // Top bar: back, title, preset, debug.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = component::onBack) {
                    Icon(Lucide.ChevronLeft, stringResource(Res.string.action_back), tint = SakuroColors.TextPrimary)
                }
                Text(
                    text = component.media.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = SakuroColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.videoQualities.size > 1) {
                    QualityButton(
                        qualities = state.videoQualities,
                        selectedId = state.selectedQualityId,
                        playingId = state.playingQualityId,
                        onSelect = component::selectVideoQuality,
                    )
                }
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
                if (state.chapters.isNotEmpty()) {
                    IconButton(onClick = onChaptersClick) {
                        Icon(
                            Lucide.ListVideo,
                            stringResource(Res.string.player_chapters),
                            tint = SakuroColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(onClick = onTracksClick) {
                    Icon(
                        Lucide.Volume2,
                        stringResource(Res.string.player_tracks),
                        tint = SakuroColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                // Live keeps Media3's latency speed control; a manual speed is not offered there.
                if (!state.isLive) {
                    Surface(
                        onClick = onSpeedClick,
                        shape = RoundedCornerShape(50),
                        color = SakuroColors.Surface.copy(alpha = 0.6f),
                        contentColor = if (abs(state.speed - 1f) < 0.01f) {
                            SakuroColors.TextMuted
                        } else {
                            SakuroColors.AccentSakura
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(
                            text = formatPlaybackSpeed(state.speed),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                // Upscale-on indicator with the resolution it actually gains.
                Surface(
                    onClick = onPresetClick,
                    shape = RoundedCornerShape(50),
                    color = if (upscaleActive) {
                        SakuroColors.GlowMagenta.copy(alpha = 0.35f)
                    } else {
                        SakuroColors.Surface.copy(alpha = 0.6f)
                    },
                    contentColor = if (upscaleActive) SakuroColors.AccentSakura else SakuroColors.TextMuted,
                    // A long custom preset name must not push the video title out of the bar.
                    modifier = Modifier.widthIn(max = PresetChipMaxWidth),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Lucide.Sparkles, null, Modifier.size(14.dp))
                        // Only the name is shortened; the resolution gain stays readable.
                        Text(
                            text = activePreset.displayName(),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (upscaleActive && upscaleGain != null) {
                            Text(text = "· $upscaleGain", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
                compare?.let { CompareButton(it) }
                PlaybackToolsButton(onToolsClick)
                IconButton(onClick = component::toggleDebugOverlay) {
                    Icon(
                        Lucide.Activity,
                        stringResource(Res.string.player_stats_for_nerds),
                        tint = SakuroColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Center transport controls; previous/next appear for files in a known folder.
            val previousVideo by component.previousVideo.collectAsState()
            val nextVideo by component.nextVideo.collectAsState()
            val hasQueue = previousVideo != null || nextVideo != null
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    if (hasQueue) 20.dp else 40.dp,
                    Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasQueue) {
                    SkipButton(
                        icon = Lucide.SkipBack,
                        contentDescription = stringResource(Res.string.session_previous),
                        onClick = component::playPrevious,
                        enabled = previousVideo != null,
                    )
                }
                if (state.canSeek()) {
                    SkipButton(
                        icon = Lucide.RotateCcw,
                        contentDescription = stringResource(Res.string.player_seek_back),
                        onClick = { component.seekBySeconds(-seekStepSec) },
                    )
                }
                Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                    if (state.status == PlaybackStatus.BUFFERING) {
                        EclipseLoader(size = 60.dp)
                    } else {
                        LaunchedEffect(requestTransportFocus) {
                            if (requestTransportFocus && transportFocus.requestFocus()) onTransportFocused()
                        }
                        PlayPauseButton(
                            isPlaying = state.isPlaying,
                            modifier = Modifier.focusRequester(transportFocus),
                            onClick = { if (state.isPlaying) component.engine.pause() else component.engine.play() },
                        )
                    }
                }
                if (state.canSeek()) {
                    SkipButton(
                        icon = Lucide.RotateCw,
                        contentDescription = stringResource(Res.string.player_seek_forward),
                        onClick = { component.seekBySeconds(seekStepSec) },
                    )
                }
                if (hasQueue) {
                    SkipButton(
                        icon = Lucide.SkipForward,
                        contentDescription = stringResource(Res.string.session_next),
                        onClick = component::playNext,
                        enabled = nextVideo != null,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Bottom bar: progress and time.
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                // Live: the bar spans the DVR window when there is one; no window — no bar.
                // Without OP/ED chapters, "+85 s" stands in for "Skip opening" on episode-length files
                // (never next to a skip button, which sits in the same corner).
                if (!state.isLive && state.durationMs >= SKIP_JUMP_MIN_DURATION_MS &&
                    SkipSegments.all(state.chapters, state.durationMs).isEmpty()
                ) {
                    SkipOpeningJumpChip(
                        onClick = component::skipOpeningLength,
                        modifier = Modifier.align(Alignment.End).padding(bottom = 4.dp),
                    )
                }
                if (!state.isLive || (state.isSeekable && state.durationMs > 0)) {
                    SakuroSeekBar(
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        bufferedMs = state.bufferedMs,
                        onSeek = { component.engine.seekTo(it) },
                        onScrub = {
                            scrubPositionMs = it
                            component.engine.scrubTo(it)
                        },
                        onScrubbingChanged = { scrubbing ->
                            if (!scrubbing) scrubPositionMs = null
                            component.engine.setScrubbing(scrubbing)
                        },
                        chapterStartsMs = state.chapters.map { it.startMs },
                    )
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
                        TimeText(formatTime(shownPositionMs))
                        val chapterIndex = Chapters.indexAt(state.chapters, shownPositionMs)
                        Text(
                            text = state.chapters.getOrNull(chapterIndex)?.displayTitle(chapterIndex).orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = SakuroColors.TextMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                        TimeText(formatTime(state.durationMs))
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeText(text: String) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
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
    val onHoldOriginal: (Boolean) -> Unit,
)

@Composable
private fun CompareButton(control: CompareControl) {
    val haptics = LocalHapticFeedback.current
    val currentControl by rememberUpdatedState(control)
    val description = stringResource(Res.string.player_compare)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(
                if (control.splitActive) SakuroColors.GlowMagenta.copy(alpha = 0.35f) else Color.Transparent,
            )
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick {
                    currentControl.onToggleSplit()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentControl.onToggleSplit() },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentControl.onHoldOriginal(true)
                    },
                    onPress = {
                        tryAwaitRelease()
                        currentControl.onHoldOriginal(false)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Lucide.Columns2,
            null,
            tint = if (control.splitActive) SakuroColors.AccentSakura else SakuroColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Live without a DVR window cannot seek; everything else can. */
internal fun PlayerState.canSeek(): Boolean = !isLive || (isSeekable && durationMs > 0)

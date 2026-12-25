package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.rinwave.sakuro.core.designsystem.EclipseLoader
import com.rinwave.sakuro.core.designsystem.SakuroMotion
import com.rinwave.sakuro.core.designsystem.SakuroScrimLabel
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.announced
import com.rinwave.sakuro.core.model.LocalHosts
import com.rinwave.sakuro.core.model.ScaleMode
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SkipSegments
import com.rinwave.sakuro.core.ui.LocalVideoSnapshotter
import com.rinwave.sakuro.core.ui.PipEffect
import com.rinwave.sakuro.core.ui.VideoSnapshotter
import com.rinwave.sakuro.core.ui.VideoSurface
import com.rinwave.sakuro.core.ui.displayName
import com.rinwave.sakuro.core.ui.rememberDiagnosticPlatform
import com.rinwave.sakuro.core.ui.rememberIsInPip
import com.rinwave.sakuro.core.ui.rememberLocalNetworkAccess
import com.rinwave.sakuro.core.ui.rememberPipEntry
import com.rinwave.sakuro.core.ui.rememberScreenshotStore
import com.rinwave.sakuro.core.ui.rememberSubtitleFilePicker
import com.rinwave.sakuro.feature.player.controls.DoubleTapSeekOverlay
import com.rinwave.sakuro.feature.player.controls.ScreenshotNotice
import com.rinwave.sakuro.feature.player.controls.ScreenshotResult
import com.rinwave.sakuro.feature.player.controls.SkipSegmentButton
import com.rinwave.sakuro.feature.player.controls.UpNextCard
import com.rinwave.sakuro.feature.player.controls.UpscaleCompareOverlay
import com.rinwave.sakuro.feature.player.gestures.EdgeLatch
import com.rinwave.sakuro.feature.player.gestures.LevelSwipeSession
import com.rinwave.sakuro.feature.player.gestures.PipSwipeSession
import com.rinwave.sakuro.feature.player.gestures.PlayerGestureCallbacks
import com.rinwave.sakuro.feature.player.gestures.PlayerGestureConfig
import com.rinwave.sakuro.feature.player.gestures.SeekSwipeSession
import com.rinwave.sakuro.feature.player.gestures.ZoomController
import com.rinwave.sakuro.feature.player.gestures.detectPlayerGestures
import com.rinwave.sakuro.feature.player.hud.HudLock
import com.rinwave.sakuro.feature.player.hud.HudPill
import com.rinwave.sakuro.feature.player.hud.HudSlot
import com.rinwave.sakuro.feature.player.hud.LevelControl
import com.rinwave.sakuro.feature.player.hud.PlayerHud
import com.rinwave.sakuro.feature.player.hud.PlayerHudHost
import com.rinwave.sakuro.feature.player.hud.hudSpring
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_compare_original
import com.rinwave.sakuro.feature.player.resources.player_controls_hide
import com.rinwave.sakuro.feature.player.resources.player_controls_show
import com.rinwave.sakuro.feature.player.resources.player_locked
import com.rinwave.sakuro.feature.player.resources.player_unlock
import com.rinwave.sakuro.feature.player.resources.player_unlock_show
import com.rinwave.sakuro.feature.player.resources.player_video
import com.rinwave.sakuro.feature.player.resources.session_reconnecting
import com.rinwave.sakuro.feature.player.resources.session_waiting_network
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

private const val CONTROLS_HIDE_DELAY_MS = 3500L

private const val SCREENSHOT_NOTICE_MS = 4_000L
internal const val UP_NEXT_COUNTDOWN_MS = 5_000L
private const val INDICATOR_LINGER_MS = 600L
internal const val DOUBLE_TAP_LINGER_MS = 800L
private const val LOADER_DELAY_MS = 300L
private const val SHORTCUT_FEEDBACK_LINGER_MS = 1_500L

private const val DISPLAY_NOTICE_MS = 5_000L
private const val UNLOCK_HINT_MS = 2_500L
private const val DEFAULT_COMPARE_SPLIT = 0.5f

/** Accumulated double-tap seek indicator, +/-N seconds per side. */
internal data class DoubleTapSeek(
    val forward: Boolean,
    val totalMs: Long,
    val targetMs: Long,
    val key: Int,
    val verticalFraction: Float,
)

internal fun PlayerState.seekStep(previous: DoubleTapSeek?, seconds: Int, verticalFraction: Float): DoubleTapSeek? {
    // The engine may still report the pre-seek position when the next double tap arrives.
    val forward = seconds > 0
    val start = previous?.targetMs ?: positionMs
    val target = copy(positionMs = start).relativeSeekTarget(seconds) ?: return null
    if (target == start) return null
    val carried = previous?.takeIf { it.forward == forward }?.totalMs ?: 0L
    return DoubleTapSeek(
        forward = forward,
        totalMs = carried + abs(target - start),
        targetMs = target,
        key = (previous?.key ?: 0) + 1,
        verticalFraction = verticalFraction,
    )
}

private data class ShortcutFeedbackEvent(val feedback: ShortcutFeedback, val sequence: Int)

/**
 * [subtitleSearch] is a row in the subtitle panel and [dialogs] are drawn over the player, except in PiP:
 * the host fills both from another feature.
 */
@Composable
public fun PlayerScreen(
    component: PlayerComponent,
    onToggleFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
    subtitleSearch: @Composable () -> Unit = {},
    dialogs: @Composable () -> Unit = {},
) {
    // The vibration switch (Settings → Controls) silences every haptic in the player subtree.
    val hapticsEnabled by component.playerHaptics.collectAsState()
    val systemHaptics = LocalHapticFeedback.current
    CompositionLocalProvider(LocalHapticFeedback provides if (hapticsEnabled) systemHaptics else NoHapticFeedback) {
        PlayerScreenContent(component, onToggleFullscreen, onExitFullscreen, subtitleSearch, dialogs)
    }
}

private object NoHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
private fun PlayerScreenContent(
    component: PlayerComponent,
    onToggleFullscreen: (() -> Unit)?,
    onExitFullscreen: (() -> Unit)?,
    subtitleSearch: @Composable () -> Unit,
    dialogs: @Composable () -> Unit,
) {
    val state by component.engine.state.collectAsState()
    val localNetwork = rememberLocalNetworkAccess()
    var wasBlocked by remember(component) { mutableStateOf(false) }
    // A link shared from another app comes here without passing the Network screen.
    LaunchedEffect(component, localNetwork.granted) {
        when {
            !component.mayBeLocal -> Unit
            !localNetwork.granted -> {
                wasBlocked = true
                if (component.networkHost?.let(LocalHosts::matches) == true) {
                    localNetwork.ask { granted -> if (!granted) component.onLocalNetworkDenied() }
                }
            }
            wasBlocked -> {
                wasBlocked = false
                component.onLocalNetworkGranted()
            }
        }
    }
    val subtitles by component.subtitlePreferences.collectAsState()
    val debugStats by component.engine.debugStats.collectAsState(initial = DebugStats())
    val adaptiveDecision by component.adaptiveDecision.collectAsState()
    val debugEnabled by component.debugOverlay.collectAsState()
    val selectedPresetId by component.selectedPresetId.collectAsState()
    val gesturesEnabled by component.gesturesEnabled.collectAsState()
    val gestureBrightness by component.gestureBrightness.collectAsState()
    val gestureVolume by component.gestureVolume.collectAsState()
    val gestureSeek by component.gestureSeek.collectAsState()
    val gestureZoom by component.gestureZoom.collectAsState()
    val gesturePip by component.gesturePip.collectAsState()
    val doubleTapSeekEnabled by component.doubleTapSeek.collectAsState()
    val doubleTapPlayPause by component.doubleTapPlayPause.collectAsState()
    val seekStepSec by component.seekStepSec.collectAsState()
    val longPressSpeedUp by component.longPressSpeedUp.collectAsState()
    val longPressSpeed by component.longPressSpeed.collectAsState()
    val gestureSensitivity by component.gestureSensitivity.collectAsState()
    val lock by component.screenLockState.collectAsState()
    val processingNotice = processingNotice(adaptiveDecision, debugStats)
    val processingReporter = remember { ProcessingStatusReporter(::logProcessingStatus) }

    LaunchedEffect(
        adaptiveDecision,
        debugStats.upscaleRuntimeState,
        debugStats.upscaleRuntimeReason,
        debugStats.upscaleDisplayLimit,
    ) {
        adaptiveDecision?.let { processingReporter.report(it, debugStats) }
    }
    // The screen-limit notice is informational: show it for a few seconds each
    // time it changes instead of covering the video for the whole playback.
    var expiredDisplayNotice by remember { mutableStateOf<ProcessingNotice?>(null) }
    LaunchedEffect(processingNotice as? ProcessingNotice.DisplayLimited) {
        val notice = processingNotice as? ProcessingNotice.DisplayLimited ?: return@LaunchedEffect
        delay(DISPLAY_NOTICE_MS)
        expiredDisplayNotice = notice
    }
    val visibleNotice = processingNotice?.takeUnless {
        it is ProcessingNotice.DisplayLimited && it == expiredDisplayNotice
    }

    val systemControls = rememberPlayerSystemControls()
    val haptics = LocalHapticFeedback.current

    // Enter PiP on backgrounding; the PiP window shows video only.
    PipEffect(
        isPlaying = state.isPlaying,
        videoWidth = state.videoWidth,
        videoHeight = state.videoHeight,
        onPlay = component.engine::play,
        onPause = component.engine::pause,
    )
    val inPip = rememberIsInPip()
    val enterPip = rememberPipEntry()

    // Android starts with the system bars hidden. Desktop delegates to its host window.
    var immersiveEnabled by remember(component) { mutableStateOf(true) }
    ImmersiveMode(enabled = immersiveEnabled && !inPip)
    val canExitFullscreen = if (supportsImmersiveMode) immersiveEnabled else onExitFullscreen != null
    val fullscreenMode = when {
        canExitFullscreen -> FullscreenMode.FULLSCREEN
        supportsImmersiveMode || onToggleFullscreen != null -> FullscreenMode.WINDOWED
        else -> FullscreenMode.UNAVAILABLE
    }
    var wasInPip by remember { mutableStateOf(inPip) }
    LaunchedEffect(inPip) {
        if (inPip != wasInPip) {
            wasInPip = inPip
            component.onPipModeChanged()
        }
    }

    var remaining by remember(component.media) { mutableStateOf(true) }
    var timelineActive by remember(component.media) { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    val platform = rememberDiagnosticPlatform()
    var report by remember(component) { mutableStateOf<String?>(null) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var category by remember(component.media) { mutableStateOf(PlaybackCategory.SUBTITLES) }
    var panelVisible by remember { mutableStateOf(false) }
    val previewReport = {
        panelVisible = false
        report = buildDiagnosticReport(debugStats, state.errorMessage, selectedPresetId, platform)
    }

    // Screenshots: the renderer registers a frame capture; the store saves to the gallery.
    val snapshotter = remember(component) { VideoSnapshotter() }
    val screenshotStore = rememberScreenshotStore()
    val screenshotScope = rememberCoroutineScope()
    var screenshotResult by remember { mutableStateOf<ScreenshotResult?>(null) }
    var screenshotBusy by remember { mutableStateOf(false) }
    val takeScreenshot: (() -> Unit)? = if (snapshotter.available && screenshotStore.supported) {
        {
            if (!screenshotBusy) {
                screenshotBusy = true
                val baseName = screenshotBaseName(component.media.title, component.engine.state.value.positionMs)
                screenshotScope.launch {
                    val image = snapshotter.capture()
                    val uri = image?.let { screenshotStore.save(it, baseName) }
                    screenshotResult = if (image != null && uri != null) {
                        ScreenshotResult.Saved(uri, image)
                    } else {
                        ScreenshotResult.Failed
                    }
                    screenshotBusy = false
                }
            }
        }
    } else {
        null
    }
    val accessibility = LocalAccessibilityManager.current
    val touchExploration = rememberTouchExploration()
    SideEffect {
        component.upNextCountdownMs = noticeTimeout(UP_NEXT_COUNTDOWN_MS, accessibility, touchExploration)
    }
    LaunchedEffect(screenshotResult) {
        if (screenshotResult != null) {
            delay(noticeTimeout(SCREENSHOT_NOTICE_MS, accessibility, touchExploration))
            screenshotResult = null
        }
    }
    var speedBoost by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableStateOf(1f) }
    // The screen can be rebuilt under a held finger while the player keeps running.
    DisposableEffect(component) {
        onDispose {
            if (speedBoost && component.lifecycle.state != Lifecycle.State.DESTROYED) {
                component.engine.setSpeed(speedBeforeBoost)
            }
        }
    }
    val zoomScope = rememberCoroutineScope()
    val zoom = remember(component.media, gesturesEnabled, gestureZoom, inPip) { ZoomController(zoomScope) }
    DisposableEffect(zoom) { onDispose { zoom.clear() } }

    // Before/after: a draggable split, or the whole original while the button is held.
    val presets by component.presets.collectAsState()
    val liveShader by component.liveShader.collectAsState()
    val activePreset = activePresetOf(presets, liveShader, state.activeUpscaleProfileId)
    val compareAvailable = component.engine.supportsUpscaleCompare && activePreset.isEnabled && !inPip
    var compareSplitMode by remember { mutableStateOf(false) }
    var compareSplit by remember { mutableStateOf(DEFAULT_COMPARE_SPLIT) }
    var compareHold by remember { mutableStateOf(false) }
    LaunchedEffect(compareAvailable) {
        if (!compareAvailable) {
            compareSplitMode = false
            compareHold = false
        }
    }
    val compare = if (compareAvailable) {
        CompareControl(
            splitActive = compareSplitMode,
            onToggleSplit = {
                // A comparison left at the whole original would look like nothing happened when it opens again.
                if (!compareSplitMode && compareSplit == 1f) compareSplit = DEFAULT_COMPARE_SPLIT
                compareSplitMode = !compareSplitMode
                panelVisible = false
                controlsVisible = false
            },
            onHoldOriginal = { compareHold = it },
            onShowOriginal = {
                compareSplit = 1f
                compareSplitMode = true
                panelVisible = false
                controlsVisible = false
            },
        )
    } else {
        null
    }
    val engineSplit = when {
        !compareAvailable -> 0f
        compareHold -> 1f
        compareSplitMode -> compareSplit
        else -> 0f
    }
    LaunchedEffect(engineSplit) { component.engine.setUpscaleCompare(engineSplit) }

    var indicator by remember { mutableStateOf<PlayerHud?>(null) }
    var gestureActive by remember { mutableStateOf(false) }
    var lingerKey by remember { mutableStateOf(0) }
    var doubleTapSeek by remember { mutableStateOf<DoubleTapSeek?>(null) }
    var shortcutsVisible by remember { mutableStateOf(false) }
    var shortcutFeedback by remember(component) { mutableStateOf<ShortcutFeedbackEvent?>(null) }
    LaunchedEffect(shortcutFeedback) {
        if (shortcutFeedback != null) {
            delay(SHORTCUT_FEEDBACK_LINGER_MS)
            shortcutFeedback = null
        }
    }
    val videoFocus = remember { FocusRequester() }
    val transportFocus = remember { FocusRequester() }
    var requestTransportFocus by remember { mutableStateOf(false) }
    var controlsHaveFocus by remember { mutableStateOf(false) }
    var videoFocused by remember { mutableStateOf(false) }
    val resumePosition by component.resumePosition.collectAsState()
    val showPlayerActions = !lock.locked && !inPip && !panelVisible
    val dialogVisible = report != null || shortcutsVisible || resumePosition != null
    val localNetworkDenied by component.localNetworkDenied.collectAsState()
    val playbackInterrupted = state.status == PlaybackStatus.ERROR || state.liveEnded ||
        state.waitsForLocalNetwork(localNetworkDenied)
    val shortcutsEnabled = !inPip && !lock.locked && !playbackInterrupted && !panelVisible &&
        !dialogVisible

    LaunchedEffect(shortcutsEnabled, controlsVisible) {
        if (shortcutsEnabled && (!controlsVisible || !videoFocused)) videoFocus.requestFocus()
    }

    fun seekWithIndicator(seconds: Int, verticalFraction: Float): Boolean {
        val seek = component.engine.state.value.seekStep(doubleTapSeek, seconds, verticalFraction) ?: return false
        component.engine.seekTo(seek.targetMs)
        doubleTapSeek = seek
        return true
    }

    val openSubtitleFile = rememberSubtitleFilePicker { uri, title ->
        component.engine.addExternalSubtitle(ExternalSubtitle(uri = uri, title = title))
        panelVisible = true
    }

    // Locking clears everything tappable; touches then only bring up the unlock button.
    LaunchedEffect(lock.locked) {
        if (lock.locked) {
            controlsVisible = false
            report = null
            shortcutsVisible = false
            panelVisible = false
            if (speedBoost) {
                speedBoost = false
                component.engine.setSpeed(speedBeforeBoost)
            }
        }
    }
    var unlockHintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(lock, touchExploration) {
        unlockHintVisible = lock.locked
        val timeout = controlsTimeout(UNLOCK_HINT_MS, accessibility, touchExploration)
        if (lock.locked && timeout != null) {
            delay(timeout)
            unlockHintVisible = false
        }
    }

    // The shackle closes once the button is on screen; later hints show it already closed.
    val shackle = remember { Animatable(if (lock.locked) 0f else 1f) }
    LaunchedEffect(lock.locked) {
        if (lock.locked) delay(SakuroMotion.HudEnterMillis.toLong())
        shackle.animateTo(if (lock.locked) 0f else 1f, hudSpring())
    }

    // Auto-hide controls during playback.
    val panelInUse = panelVisible || dialogVisible
    val controlsInUse = compareHold || controlsHaveFocus || panelInUse || timelineActive
    LaunchedEffect(controlsVisible, state.isPlaying, controlsInUse, touchExploration) {
        val timeout = controlsTimeout(CONTROLS_HIDE_DELAY_MS, accessibility, touchExploration)
            ?: return@LaunchedEffect
        if (controlsVisible && state.isPlaying && !controlsInUse) {
            delay(timeout)
            controlsVisible = false
        }
    }

    // Keep the gesture indicator briefly after the finger is released.
    LaunchedEffect(lingerKey) {
        if (lingerKey > 0) {
            delay(INDICATOR_LINGER_MS)
            if (!gestureActive) indicator = null
        }
    }

    // Fade the double-tap badge after the tap series ends.
    LaunchedEffect(doubleTapSeek?.key) {
        if (doubleTapSeek != null) {
            delay(DOUBLE_TAP_LINGER_MS)
            doubleTapSeek = null
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                viewport = it
                zoom.clear()
                component.onViewportSizeChanged(it.width, it.height)
            }
            .onPreviewKeyEvent { event ->
                val hasModifier =
                    event.isAltPressed || event.isCtrlPressed || event.isMetaPressed || event.isShiftPressed
                if (!shortcutsEnabled || hasModifier) return@onPreviewKeyEvent false

                val fromDpad = event.isDpadInput()
                if (fromDpad && videoFocused && event.key.isDirectionKey()) {
                    if (event.type == KeyEventType.KeyDown) {
                        requestTransportFocus = true
                        controlsVisible = true
                    }
                    return@onPreviewKeyEvent true
                }
                val key = if (fromDpad) event.key else event.shortcutKey()
                val shortcut = shortcutFor(key, videoFocused, seekStepSec, fromDpad, fullscreenMode)
                    ?: return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) {
                    val feedback = when (shortcut.command) {
                        ShortcutCommand.HELP -> {
                            shortcutsVisible = true
                            null
                        }
                        ShortcutCommand.MUTE -> if (component.toggleMute()) {
                            ShortcutFeedback.MUTED
                        } else {
                            ShortcutFeedback.UNMUTED
                        }
                        ShortcutCommand.SUBTITLES -> when (component.toggleSubtitles()) {
                            SubtitleToggleResult.ENABLED -> ShortcutFeedback.SUBTITLES_ON
                            SubtitleToggleResult.DISABLED -> ShortcutFeedback.SUBTITLES_OFF
                            SubtitleToggleResult.UNAVAILABLE -> ShortcutFeedback.SUBTITLES_UNAVAILABLE
                        }
                        ShortcutCommand.FULLSCREEN, ShortcutCommand.EXIT_FULLSCREEN -> {
                            val enterFullscreen = shortcut.command == ShortcutCommand.FULLSCREEN && !canExitFullscreen
                            when {
                                supportsImmersiveMode -> immersiveEnabled = enterFullscreen
                                shortcut.command == ShortcutCommand.EXIT_FULLSCREEN -> onExitFullscreen?.invoke()
                                else -> onToggleFullscreen?.invoke()
                            }
                            fullscreenFeedback(enterFullscreen, systemBars = supportsImmersiveMode)
                        }
                        ShortcutCommand.PLAY_PAUSE -> {
                            if (component.engine.state.value.isPlaying) {
                                component.engine.pause()
                                ShortcutFeedback.PAUSED
                            } else {
                                component.engine.play()
                                ShortcutFeedback.PLAYING
                            }
                        }
                        ShortcutCommand.SEEK -> if (seekWithIndicator(shortcut.seekSeconds, verticalFraction = 0.5f)) {
                            null
                        } else {
                            doubleTapSeek = null
                            component.engine.state.value.failedSeekFeedback(shortcut.seekSeconds)
                        }
                    }
                    shortcutFeedback = feedback?.let {
                        ShortcutFeedbackEvent(it, (shortcutFeedback?.sequence ?: 0) + 1)
                    }
                }
                true
            },
    ) {
        CompositionLocalProvider(LocalVideoSnapshotter provides snapshotter) {
            VideoSurface(
                component.engine,
                ScaleMode.FIT,
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom.value.scale
                        scaleY = zoom.value.scale
                        translationX = zoom.value.offset.x
                        translationY = zoom.value.offset.y
                    },
                subtitles = subtitles,
            )
        }

        // Gestures: tap toggles controls, double tap seeks or pauses, long press gives 2x speed,
        // and swipes/pinch live in a separate pointerInput (detectPlayerGestures).
        // Live without a DVR window has nothing to seek in: seek gestures turn off there.
        val canSeek = state.canSeek()
        if (!inPip) {
            val videoLabel = stringResource(Res.string.player_video)
            val toggleLabel = stringResource(
                if (controlsVisible) Res.string.player_controls_hide else Res.string.player_controls_show,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (showPlayerActions) {
                            Modifier.semantics {
                                contentDescription = videoLabel
                                onClick(toggleLabel) {
                                    controlsVisible = !controlsVisible
                                    true
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .focusRequester(videoFocus)
                    .onFocusChanged { videoFocused = it.isFocused }
                    .focusable(enabled = shortcutsEnabled)
                    .pointerInput(zoom, doubleTapSeekEnabled, doubleTapPlayPause, longPressSpeedUp, seekStepSec) {
                        // A disabled double tap is passed as null so single taps answer without the
                        // double-tap timeout; with seek off, a double tap anywhere toggles play/pause.
                        val doubleTapEnabled = doubleTapSeekEnabled || doubleTapPlayPause
                        val onDoubleTap: (Offset) -> Unit = { offset ->
                            val seekable = doubleTapSeekEnabled && component.engine.state.value.canSeek()
                            val yFraction = (offset.y / size.height).coerceIn(0f, 1f)
                            when {
                                seekable && offset.x < size.width / 3f -> {
                                    if (seekWithIndicator(-seekStepSec, yFraction)) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }

                                seekable && offset.x > size.width * 2f / 3f -> {
                                    if (seekWithIndicator(seekStepSec, yFraction)) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }

                                zoom.value.scale > 1f && offset.x in size.width / 3f..size.width * 2f / 3f -> {
                                    zoom.reset()
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }

                                doubleTapPlayPause -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (state.isPlaying) component.engine.pause() else component.engine.play()
                                }

                                else -> Unit
                            }
                        }
                        val onLongPress: (Offset) -> Unit = {
                            if (!speedBoost) speedBeforeBoost = component.engine.state.value.speed
                            speedBoost = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            component.engine.setSpeed(longPressSpeed)
                        }
                        detectTapGestures(
                            onTap = {
                                controlsVisible = !controlsVisible
                            },
                            onDoubleTap = onDoubleTap.takeIf { doubleTapEnabled },
                            onLongPress = onLongPress.takeIf { longPressSpeedUp },
                            onPress = {
                                tryAwaitRelease()
                                if (speedBoost) {
                                    speedBoost = false
                                    component.engine.setSpeed(speedBeforeBoost)
                                }
                            },
                        )
                    }
                    .pointerInput(
                        zoom,
                        gesturesEnabled,
                        gestureBrightness,
                        gestureVolume,
                        gestureSeek,
                        gestureZoom,
                        gesturePip,
                        enterPip,
                        canSeek,
                    ) {
                        if (!gesturesEnabled) return@pointerInput

                        var seekSession: SeekSwipeSession? = null
                        var seekStartMs = 0L
                        var seekTargetMs = 0L
                        var levelSession: LevelSwipeSession? = null
                        var levelControl = LevelControl.BRIGHTNESS
                        var pipSession: PipSwipeSession? = null
                        var pipArmed = false
                        // Haptic ticks when a swipe hits a bound or arms PiP (docs/product/features.md §3).
                        var seekEdge = EdgeLatch()
                        var levelEdge = EdgeLatch()
                        var pipEdge = EdgeLatch()

                        val gestureConfig = PlayerGestureConfig(
                            seek = gestureSeek && canSeek,
                            brightness = gestureBrightness,
                            volume = gestureVolume,
                            zoom = gestureZoom,
                            pip = gesturePip && enterPip != null,
                        )
                        val callbacks = object : PlayerGestureCallbacks {
                            override fun onSeekStart() {
                                gestureActive = true
                                val current = component.engine.state.value
                                seekStartMs = current.positionMs
                                seekTargetMs = current.positionMs
                                seekSession = SeekSwipeSession(
                                    startPositionMs = current.positionMs,
                                    durationMs = current.durationMs,
                                    widthPx = size.width.toFloat(),
                                    sensitivity = gestureSensitivity,
                                )
                                seekEdge = EdgeLatch(current.isAtSeekBound(current.positionMs))
                                component.engine.setScrubbing(true)
                            }

                            override fun onSeekDrag(totalDxPx: Float) {
                                val session = seekSession ?: return
                                seekTargetMs = session.positionFor(totalDxPx)
                                val current = component.engine.state.value
                                if (seekEdge.update(current.isAtSeekBound(seekTargetMs))) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                indicator = PlayerHud.Seek(seekTargetMs, seekTargetMs - seekStartMs)
                                component.engine.scrubTo(seekTargetMs)
                            }

                            override fun onSeekEnd() {
                                if (seekSession != null) component.engine.seekTo(seekTargetMs)
                                component.engine.setScrubbing(false)
                                seekSession = null
                                gestureActive = false
                                lingerKey++
                            }

                            override fun onLevelStart(leftSide: Boolean) {
                                gestureActive = true
                                levelControl = if (leftSide) LevelControl.BRIGHTNESS else LevelControl.VOLUME
                                val start = when (levelControl) {
                                    LevelControl.BRIGHTNESS -> systemControls.brightness
                                    LevelControl.VOLUME -> systemControls.volume
                                }
                                levelSession = LevelSwipeSession(start, size.height.toFloat(), gestureSensitivity)
                                levelEdge = EdgeLatch(start.isLevelBound())
                            }

                            override fun onLevelDrag(totalDyPx: Float) {
                                val session = levelSession ?: return
                                val level = session.levelFor(totalDyPx)
                                if (levelEdge.update(level.isLevelBound())) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                when (levelControl) {
                                    LevelControl.BRIGHTNESS -> systemControls.setBrightness(level)
                                    LevelControl.VOLUME -> systemControls.setVolume(level)
                                }
                                indicator = PlayerHud.Level(levelControl, level)
                            }

                            override fun onLevelEnd() {
                                levelSession = null
                                gestureActive = false
                                lingerKey++
                            }

                            override fun onPinch(focus: Offset, pan: Offset, factor: Float, timeMs: Long) {
                                // A readout lingering from the previous swipe must not cover the zoom.
                                indicator = null
                                val video = component.engine.state.value
                                val frame = IntSize(video.videoWidth, video.videoHeight)
                                if (zoom.drag(size, frame, focus, pan, factor, timeMs)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }

                            override fun onPinchEnd(timeMs: Long) {
                                val video = component.engine.state.value
                                val frame = IntSize(video.videoWidth, video.videoHeight)
                                if (zoom.release(size, frame, timeMs)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }

                            override fun onPipStart() {
                                gestureActive = true
                                pipSession = PipSwipeSession(size.height.toFloat(), gestureSensitivity)
                                pipArmed = false
                                pipEdge = EdgeLatch()
                                indicator = PlayerHud.Pip(armed = false)
                            }

                            override fun onPipDrag(totalDyPx: Float) {
                                val session = pipSession ?: return
                                pipArmed = session.isArmed(totalDyPx)
                                if (pipEdge.update(pipArmed)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                indicator = PlayerHud.Pip(pipArmed)
                            }

                            override fun onPipEnd() {
                                val enter = pipArmed && pipSession != null
                                pipSession = null
                                pipArmed = false
                                gestureActive = false
                                indicator = null
                                if (enter) {
                                    controlsVisible = false
                                    enterPip?.invoke()
                                }
                            }
                        }
                        detectPlayerGestures(gestureConfig, callbacks)
                    },
            )
        }

        if (compareAvailable && compareSplitMode && !compareHold) {
            UpscaleCompareOverlay(
                split = compareSplit,
                videoWidth = state.videoWidth,
                videoHeight = state.videoHeight,
                zoom = zoom.value,
                originalLabel = stringResource(Res.string.player_compare_original),
                processedLabel = activePreset.displayName(),
                onSplitChange = { compareSplit = it },
                onTap = { controlsVisible = !controlsVisible },
            )
        }

        val showLoader = delayedLoader(state.status == PlaybackStatus.BUFFERING && !inPip)
        val showControls = controlsVisible && showPlayerActions
        val adaptive by component.sceneAccent.collectAsState()
        val ambientVisible = (showControls || panelVisible) && !inPip && !dialogVisible
        val ambient = rememberSceneTint(
            sample = if (adaptive) snapshotter.sampleScene else null,
            visible = ambientVisible && !compareHold && !compareSplitMode,
            state = state,
        )
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            PlayerControls(
                showLoader = showLoader,
                ambient = ambient,
                component = component,
                modifier = Modifier.onFocusChanged { controlsHaveFocus = it.hasFocus }.focusGroup(),
                transportFocus = transportFocus,
                requestTransportFocus = requestTransportFocus,
                onTransportFocused = { requestTransportFocus = false },
                onScrubbingChanged = { timelineActive = it },
                showRemaining = remaining,
                onToggleTime = { remaining = !remaining },
                upscaleActive = activePreset.isEnabled,
                compare = compare,
                onOpenPanel = { target ->
                    if (target != null) category = target
                    panelVisible = true
                },
                onScreenshotClick = takeScreenshot,
                onLockClick = if (screenLockSupported) component::lockScreen else null,
            )
        }

        PlayerShortcutFeedback(
            feedback = shortcutFeedback?.feedback?.takeIf { shortcutsEnabled },
            modifier = Modifier.align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 60.dp, end = SakuroSpacing.md, start = SakuroSpacing.md),
        )

        // Compact feedback sits top-center; level swipes use side rails near the gesture.
        if (!inPip) {
            PlayerHudHost(
                gesture = indicator,
                original = compareHold && compareAvailable,
                speed = longPressSpeed.takeIf { speedBoost },
                zoom = zoom,
                belowNotice = visibleNotice != null,
                previewUri = component.media.uri.takeUnless { component.isStreamed || state.isLive },
                chapters = state.chapters,
            )
        }

        // Double-tap seek feedback: side lens with ripples.
        if (!inPip) {
            doubleTapSeek?.let { seek ->
                DoubleTapSeekOverlay(
                    forward = seek.forward,
                    seconds = ((seek.totalMs + 500) / 1000).toInt().coerceAtLeast(1),
                    rippleKey = seek.key,
                    verticalFraction = seek.verticalFraction,
                    modifier = Modifier
                        .align(if (seek.forward) Alignment.CenterEnd else Alignment.CenterStart)
                        .fillMaxWidth(0.45f),
                )
            }
        }

        val skipSegment = SkipSegments.at(state.chapters, state.positionMs, state.durationMs)
            ?.takeIf { !state.isLive }
        if (skipSegment != null && showPlayerActions) {
            SkipSegmentButton(
                kind = skipSegment.kind,
                onClick = { component.skipSegment(skipSegment) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = SakuroSpacing.md, bottom = 96.dp),
            )
        }

        screenshotResult?.takeIf { !lock.locked && !inPip }?.let { result ->
            ScreenshotNotice(
                result = result,
                onShare = screenshotStore::share,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 64.dp, start = SakuroSpacing.sm, end = SakuroSpacing.sm),
            )
        }

        val upNext by component.upNext.collectAsState()
        upNext?.takeIf { showPlayerActions }?.let { next ->
            UpNextCard(
                title = next.video.title,
                secondsLeft = next.secondsLeft,
                onPlay = component::playNext,
                onCancel = component::cancelUpNext,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = SakuroSpacing.md, bottom = 96.dp),
            )
        }

        // Buffering without controls shows the brand loader in the center.
        if (showLoader && !controlsVisible && !panelVisible) {
            EclipseLoader(Modifier.align(Alignment.Center))
        }

        // Network streams: say why the picture is stalled instead of an endless spinner.
        if (showLoader && state.reconnectAttempt > 0) {
            val message = if (state.waitingForNetwork) {
                stringResource(Res.string.session_waiting_network)
            } else {
                stringResource(Res.string.session_reconnecting, state.reconnectAttempt, state.maxReconnectAttempts)
            }
            SakuroScrimLabel(
                text = message,
                modifier = Modifier.align(Alignment.Center).padding(top = 120.dp).announced(message),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
            )
        }

        AnimatedVisibility(
            visible = visibleNotice != null && !inPip && !panelVisible,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp, start = SakuroSpacing.sm, end = SakuroSpacing.sm),
        ) {
            visibleNotice?.let { ProcessingStatusBanner(it) }
        }

        if (debugEnabled && !inPip && !panelVisible) {
            DebugOverlay(
                component = component,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = SakuroSpacing.sm, top = 64.dp),
            )
        }

        AnimatedVisibility(
            visible = panelVisible && !inPip,
            enter = fadeIn(),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = if (compareHold) 0f else 1f },
        ) {
            val audioDelayMs by component.audioDelayMs.collectAsState()
            PlaybackPanel(
                ambient = ambient,
                panelModifier = Modifier.animateEnterExit(
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(tween(210), targetOffsetY = { it }),
                ),
                component = component,
                state = state,
                stats = debugStats,
                category = category.availableFor(state),
                presetId = selectedPresetId,
                presetName = activePreset.displayName(),
                compare = compare,
                onDiagnostics = previewReport,
                onShowShortcuts = {
                    panelVisible = false
                    shortcutsVisible = true
                },
                onCategory = { category = it },
                audioDelayMs = audioDelayMs,
                subtitleDelayMs = subtitles.delayMs.toInt(),
                scale = zoom.value.scale,
                viewport = viewport,
                onScale = zoom::setScale,
                onExternalSubtitleClick = openSubtitleFile,
                subtitleSearch = subtitleSearch,
                onDismiss = {
                    panelVisible = false
                    controlsVisible = true
                },
            )
        }
        if (!inPip) dialogs()
        // Above the gesture layer, a locked screen swallows every touch (siblings below get none).
        if (lock.locked && !inPip) {
            val lockedLabel = stringResource(Res.string.player_locked)
            val showUnlockLabel = stringResource(Res.string.player_unlock_show)
            Box(
                Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = lockedLabel
                        onClick(showUnlockLabel) {
                            component.onLockedInput()
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { component.onLockedInput() })
                    },
            )
        }
        // Outside the locked branch, so the button can play its exit after unlocking.
        HudSlot(
            state = Unit.takeIf { unlockHintVisible && !inPip },
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = SakuroSpacing.sm),
        ) {
            HudPill(
                onClick = {
                    if (lock.locked) {
                        component.unlockScreen()
                        controlsVisible = true
                    }
                },
            ) {
                HudLock { shackle.value }
                Text(stringResource(Res.string.player_unlock))
            }
        }

        if (!inPip) {
            if (shortcutsVisible && !lock.locked) {
                PlayerShortcutsDialog(seekStepSec, fullscreenAvailable = fullscreenMode != FullscreenMode.UNAVAILABLE) {
                    shortcutsVisible = false
                }
            }
            PlaybackSessionUi(
                component = component,
                report = report,
                onDismissReport = { report = null },
                onDiagnostics = previewReport,
            )
        }
    }
}

/** A seek target at the very start or end of the media (a haptic tick while scrubbing). */
private fun PlayerState.isAtSeekBound(targetMs: Long): Boolean =
    targetMs <= 0L || (durationMs > 0L && targetMs >= durationMs)

/** Brightness/volume at 0 % or 100 %. */
private fun Float.isLevelBound(): Boolean = this <= 0f || this >= 1f

@Composable
private fun delayedLoader(buffering: Boolean): Boolean {
    if (!buffering) return false
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADER_DELAY_MS)
        visible = true
    }
    return visible
}

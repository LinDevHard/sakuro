package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.EclipseLoader
import com.rinwave.sakuro.core.designsystem.SakuroColors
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
import com.rinwave.sakuro.core.ui.formatMultiplier
import com.rinwave.sakuro.core.ui.rememberIsInPip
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
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_compare_original
import com.rinwave.sakuro.feature.player.resources.player_unlock
import com.rinwave.sakuro.feature.player.resources.session_reconnecting
import com.rinwave.sakuro.feature.player.resources.session_waiting_network
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val CONTROLS_HIDE_DELAY_MS = 3500L

private const val SCREENSHOT_NOTICE_MS = 4_000L
private const val INDICATOR_LINGER_MS = 600L
private const val DOUBLE_TAP_LINGER_MS = 650L
private const val SHORTCUT_FEEDBACK_LINGER_MS = 1_500L

private const val DISPLAY_NOTICE_MS = 5_000L
private const val UNLOCK_HINT_MS = 2_500L
private const val DEFAULT_COMPARE_SPLIT = 0.5f

/** Accumulated double-tap seek indicator, +/-N seconds per side. */
private data class DoubleTapSeek(
    val forward: Boolean,
    val totalSec: Int,
    val key: Int,
    val verticalFraction: Float,
)

private data class ShortcutFeedbackEvent(val feedback: ShortcutFeedback, val sequence: Int)

@Composable
public fun PlayerScreen(
    component: PlayerComponent,
    onToggleFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
) {
    // The vibration switch (Settings → Controls) silences every haptic in the player subtree.
    val hapticsEnabled by component.playerHaptics.collectAsState()
    val systemHaptics = LocalHapticFeedback.current
    CompositionLocalProvider(LocalHapticFeedback provides if (hapticsEnabled) systemHaptics else NoHapticFeedback) {
        PlayerScreenContent(component, onToggleFullscreen, onExitFullscreen)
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
) {
    val state by component.engine.state.collectAsState()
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

    var controlsVisible by remember { mutableStateOf(true) }
    var toolsVisible by remember { mutableStateOf(false) }
    var presetSheetVisible by remember { mutableStateOf(false) }
    var speedSheetVisible by remember { mutableStateOf(false) }
    var tracksSheetVisible by remember { mutableStateOf(false) }
    var chaptersSheetVisible by remember { mutableStateOf(false) }

    // Screenshots: the renderer registers a frame capture; the store saves to the gallery.
    val snapshotter = remember { VideoSnapshotter() }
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
    LaunchedEffect(screenshotResult) {
        if (screenshotResult != null) {
            delay(SCREENSHOT_NOTICE_MS)
            screenshotResult = null
        }
    }
    val closeSheets = {
        presetSheetVisible = false
        speedSheetVisible = false
        tracksSheetVisible = false
        chaptersSheetVisible = false
    }
    var speedBoost by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableStateOf(1f) }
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
    val engineSplit = when {
        !compareAvailable -> 0f
        compareHold -> 1f
        compareSplitMode -> compareSplit
        else -> 0f
    }
    LaunchedEffect(engineSplit) { component.engine.setUpscaleCompare(engineSplit) }

    var indicator by remember { mutableStateOf<GestureIndicator?>(null) }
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
    val sheetVisible = presetSheetVisible || speedSheetVisible || tracksSheetVisible || chaptersSheetVisible
    val dialogVisible = toolsVisible || shortcutsVisible || resumePosition != null
    val playbackInterrupted = state.status == PlaybackStatus.ERROR || state.liveEnded
    val shortcutsEnabled = !inPip && !lock.locked && !playbackInterrupted && !sheetVisible && !dialogVisible

    LaunchedEffect(shortcutsEnabled, controlsVisible) {
        if (shortcutsEnabled && (!controlsVisible || !videoFocused)) videoFocus.requestFocus()
    }

    fun seekWithIndicator(seconds: Int, verticalFraction: Float): Boolean {
        if (!component.seekBySeconds(seconds)) return false
        val forward = seconds > 0
        val previous = doubleTapSeek
        doubleTapSeek = DoubleTapSeek(
            forward = forward,
            totalSec = (previous?.takeIf { it.forward == forward }?.totalSec ?: 0) + kotlin.math.abs(seconds),
            key = (previous?.key ?: 0) + 1,
            verticalFraction = verticalFraction,
        )
        return true
    }

    val openSubtitleFile = rememberSubtitleFilePicker { uri, title ->
        component.engine.addExternalSubtitle(ExternalSubtitle(uri = uri, title = title))
        tracksSheetVisible = true
    }

    // Locking clears everything tappable; touches then only bring up the unlock button.
    LaunchedEffect(lock.locked) {
        if (lock.locked) {
            controlsVisible = false
            toolsVisible = false
            shortcutsVisible = false
            closeSheets()
            if (speedBoost) {
                speedBoost = false
                component.engine.setSpeed(speedBeforeBoost)
            }
        }
    }
    var unlockHintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(lock) {
        unlockHintVisible = lock.locked
        if (lock.locked) {
            delay(UNLOCK_HINT_MS)
            unlockHintVisible = false
        }
    }

    // Auto-hide controls during playback.
    LaunchedEffect(controlsVisible, state.isPlaying, compareHold, controlsHaveFocus) {
        val controlsInUse = compareHold || controlsHaveFocus
        if (controlsVisible && state.isPlaying && !controlsInUse) {
            delay(CONTROLS_HIDE_DELAY_MS)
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
            Box(
                Modifier
                    .fillMaxSize()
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
                                // A tap beside an open sheet closes it instead of toggling controls.
                                val anySheet = listOf(
                                    presetSheetVisible,
                                    speedSheetVisible,
                                    tracksSheetVisible,
                                    chaptersSheetVisible,
                                ).any { it }
                                if (anySheet) {
                                    closeSheets()
                                } else {
                                    controlsVisible = !controlsVisible
                                }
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
                                indicator = GestureIndicator.Seek(seekTargetMs, seekTargetMs - seekStartMs)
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
                                indicator = GestureIndicator.Level(levelControl, level)
                            }

                            override fun onLevelEnd() {
                                levelSession = null
                                gestureActive = false
                                lingerKey++
                            }

                            override fun onPinch(focus: Offset, pan: Offset, factor: Float, timeMs: Long) {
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
                                indicator = GestureIndicator.Pip(armed = false)
                            }

                            override fun onPipDrag(totalDyPx: Float) {
                                val session = pipSession ?: return
                                pipArmed = session.isArmed(totalDyPx)
                                if (pipEdge.update(pipArmed)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                indicator = GestureIndicator.Pip(pipArmed)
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

        AnimatedVisibility(
            visible = compareHold && compareAvailable,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp),
        ) {
            Badge(stringResource(Res.string.player_compare_original))
        }

        AnimatedVisibility(
            visible = speedBoost && !inPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 48.dp),
        ) {
            Badge("${formatMultiplier(longPressSpeed)}×")
        }

        AnimatedVisibility(
            visible = controlsVisible && !lock.locked && !inPip,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PlayerControls(
                component = component,
                modifier = Modifier.onFocusChanged { controlsHaveFocus = it.hasFocus }.focusGroup(),
                transportFocus = transportFocus,
                requestTransportFocus = requestTransportFocus,
                onTransportFocused = { requestTransportFocus = false },
                upscaleGain = upscaleGainLabel(debugStats),
                onToolsClick = { toolsVisible = true },
                onPresetClick = {
                    closeSheets()
                    presetSheetVisible = true
                },
                onSpeedClick = {
                    closeSheets()
                    speedSheetVisible = true
                },
                onTracksClick = {
                    closeSheets()
                    tracksSheetVisible = true
                },
                onChaptersClick = {
                    closeSheets()
                    chaptersSheetVisible = true
                },
                onScreenshotClick = takeScreenshot,
                onLockClick = if (screenLockSupported) component::lockScreen else null,
                compare = if (compareAvailable) {
                    CompareControl(
                        splitActive = compareSplitMode,
                        onToggleSplit = { compareSplitMode = !compareSplitMode },
                        onHoldOriginal = { compareHold = it },
                    )
                } else {
                    null
                },
            )
        }

        PlayerShortcutFeedback(
            feedback = shortcutFeedback?.feedback?.takeIf { shortcutsEnabled },
            modifier = Modifier.align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 60.dp, end = 16.dp, start = 16.dp),
        )

        // Compact feedback sits top-center; level swipes use side rails near the gesture.
        if (!inPip) {
            ZoomBadge(
                zoom,
                Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = if (visibleNotice == null) 48.dp else 124.dp),
            )
            indicator?.let { current ->
                when (current) {
                    is GestureIndicator.Level -> LevelIndicatorRail(
                        indicator = current,
                        modifier = Modifier
                            .align(
                                when (current.control) {
                                    LevelControl.BRIGHTNESS -> Alignment.CenterStart
                                    LevelControl.VOLUME -> Alignment.CenterEnd
                                },
                            )
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 18.dp),
                    )

                    is GestureIndicator.Top -> TopGestureIndicatorBadge(
                        current,
                        Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(top = 48.dp),
                    )
                }
            }
        }

        // Double-tap seek feedback: side lens with ripples.
        if (!inPip) {
            doubleTapSeek?.let { seek ->
                DoubleTapSeekOverlay(
                    forward = seek.forward,
                    seconds = seek.totalSec,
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
        if (skipSegment != null && !lock.locked && !inPip) {
            SkipSegmentButton(
                kind = skipSegment.kind,
                onClick = { component.skipSegment(skipSegment) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 16.dp, bottom = 96.dp),
            )
        }

        screenshotResult?.takeIf { !lock.locked && !inPip }?.let { result ->
            ScreenshotNotice(
                result = result,
                onShare = screenshotStore::share,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 64.dp, start = 12.dp, end = 12.dp),
            )
        }

        val upNext by component.upNext.collectAsState()
        upNext?.takeIf { !lock.locked && !inPip }?.let { next ->
            UpNextCard(
                title = next.video.title,
                secondsLeft = next.secondsLeft,
                onPlay = component::playNext,
                onCancel = component::cancelUpNext,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 16.dp, bottom = 96.dp),
            )
        }

        // Buffering without controls shows the brand loader in the center.
        if (state.status == PlaybackStatus.BUFFERING && !controlsVisible && !inPip) {
            EclipseLoader(Modifier.align(Alignment.Center))
        }

        // Network streams: say why the picture is stalled instead of an endless spinner.
        if (state.status == PlaybackStatus.BUFFERING && state.reconnectAttempt > 0 && !inPip) {
            Text(
                text = if (state.waitingForNetwork) {
                    stringResource(Res.string.session_waiting_network)
                } else {
                    stringResource(Res.string.session_reconnecting, state.reconnectAttempt, state.maxReconnectAttempts)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = SakuroColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 120.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        AnimatedVisibility(
            visible = visibleNotice != null && !inPip,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp, start = 12.dp, end = 12.dp),
        ) {
            visibleNotice?.let { ProcessingStatusBanner(it) }
        }

        if (debugEnabled && !inPip) {
            DebugOverlay(
                component = component,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 12.dp, top = 64.dp),
            )
        }

        AnimatedVisibility(
            visible = presetSheetVisible && !inPip,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PresetSheet(
                component = component,
                activePresetId = selectedPresetId,
                onDismiss = { presetSheetVisible = false },
            )
        }

        AnimatedVisibility(
            visible = speedSheetVisible && !inPip,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SpeedSheet(
                currentSpeed = state.speed,
                onSpeedSelected = { speed ->
                    component.engine.setSpeed(speed)
                    speedSheetVisible = false
                },
            )
        }

        AnimatedVisibility(
            visible = tracksSheetVisible && !inPip,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val audioDelayMs by component.audioDelayMs.collectAsState()
            TracksSheet(
                tracks = state.tracks,
                audioDelayMs = audioDelayMs,
                onAudioDelayChange = component::setAudioDelay,
                onExternalSubtitleClick = openSubtitleFile,
                onTrackSelected = {
                    component.selectTrack(it)
                    tracksSheetVisible = false
                },
            )
        }
        AnimatedVisibility(
            visible = chaptersSheetVisible && !inPip,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ChaptersSheet(
                chapters = state.chapters,
                positionMs = state.positionMs,
                onChapterSelected = { chapter ->
                    component.engine.seekTo(chapter.startMs)
                    chaptersSheetVisible = false
                },
            )
        }
        // Above the gesture layer, a locked screen swallows every touch (siblings below get none).
        if (lock.locked && !inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { component.onLockedInput() })
                    },
            )
            AnimatedVisibility(
                visible = unlockHintVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 24.dp),
            ) {
                UnlockButton(
                    onClick = {
                        component.unlockScreen()
                        controlsVisible = true
                    },
                )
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
                stats = debugStats,
                presetId = selectedPresetId,
                toolsVisible = toolsVisible,
                onDismissTools = { toolsVisible = false },
                onShowShortcuts = {
                    toolsVisible = false
                    shortcutsVisible = true
                },
            )
        }
    }
}

@Composable
private fun UnlockButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = SakuroColors.Background.copy(alpha = 0.75f),
        contentColor = SakuroColors.TextPrimary,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Lucide.Lock, null, Modifier.size(20.dp), tint = SakuroColors.AccentSakura)
            Text(stringResource(Res.string.player_unlock), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun Badge(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = SakuroColors.Background.copy(alpha = 0.7f),
        contentColor = SakuroColors.AccentSakura,
    ) {
        Text(text, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), fontSize = 14.sp)
    }
}

/** A seek target at the very start or end of the media (a haptic tick while scrubbing). */
private fun PlayerState.isAtSeekBound(targetMs: Long): Boolean =
    targetMs <= 0L || (durationMs > 0L && targetMs >= durationMs)

/** Brightness/volume at 0 % or 100 %. */
private fun Float.isLevelBound(): Boolean = this <= 0f || this >= 1f

package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import com.rinwave.sakuro.core.model.ScaleMode
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.ui.LocalVideoSnapshotter
import com.rinwave.sakuro.core.ui.PipEffect
import com.rinwave.sakuro.core.ui.VideoSnapshotter
import com.rinwave.sakuro.core.ui.VideoSurface
import com.rinwave.sakuro.core.ui.displayName
import com.rinwave.sakuro.core.ui.rememberDiagnosticPlatform
import com.rinwave.sakuro.core.ui.rememberIsInPip
import com.rinwave.sakuro.core.ui.rememberPipEntry
import com.rinwave.sakuro.core.ui.rememberSubtitleFilePicker
import com.rinwave.sakuro.feature.player.controls.UpscaleCompareOverlay
import com.rinwave.sakuro.feature.player.gestures.ZoomController
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_compare_original
import org.jetbrains.compose.resources.stringResource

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
    val hapticsEnabled by component.settings.playerHaptics.collectAsState()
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
    val debugStats by component.engine.debugStats.collectAsState(initial = DebugStats())
    val selectedPresetId by component.upscale.selectedPresetId.collectAsState()
    val activePreset = rememberActivePreset(component, state)
    val ui = rememberPlayerScreenState(component)
    val screenshots = rememberPlayerScreenshots(component)

    LocalNetworkEffect(component)
    UpNextTimeoutEffect(component)
    val inPip = rememberPlayerPip(component, state)
    val enterPip = rememberPipEntry()
    val fullscreen = rememberFullscreenControl(component, inPip, onToggleFullscreen, onExitFullscreen)
    val mode = playerScreenMode(component, ui, state, inPip)
    val zoom = rememberZoomController(component, inPip)
    val compare = rememberUpscaleCompare(
        component,
        available = EngineFeature.UPSCALE_COMPARE in component.engineFeatures && activePreset.isEnabled && !inPip,
        onStart = ui::showVideoOnly,
    )
    PlayerScreenTimers(ui, mode, playing = state.isPlaying, comparing = compare.showsOriginal)

    val notice = rememberProcessingNotice(component, debugStats)
    val showLoader = delayedLoader(state.status == PlaybackStatus.BUFFERING && !inPip)
    val platform = rememberDiagnosticPlatform()
    val previewReport = {
        ui.showReport(buildDiagnosticReport(debugStats, state.errorMessage, selectedPresetId, platform))
    }
    val keyboard = PlayerKeyboard(component, ui, fullscreen, enabled = mode.acceptsShortcuts)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                ui.viewport = it
                zoom.clear()
                component.upscale.onViewportSizeChanged(it.width, it.height)
            }
            .onPreviewKeyEvent(keyboard::onKey),
    ) {
        PlayerVideo(component, screenshots.snapshotter, zoom)
        if (!inPip) {
            // Live without a DVR window has nothing to seek in: seek gestures turn off there.
            PlayerGestureLayer(component, ui, mode, zoom, canSeek = state.canSeek(), enterPip = enterPip)
        }
        if (compare.available && compare.showsSplit) {
            UpscaleCompareOverlay(
                split = compare.split,
                videoWidth = state.videoWidth,
                videoHeight = state.videoHeight,
                zoom = zoom.value,
                originalLabel = stringResource(Res.string.player_compare_original),
                processedLabel = activePreset.displayName(),
                onSplitChange = { compare.split = it },
                onTap = ui::toggleControls,
            )
        }

        val ambient = rememberPlayerTint(component, ui, mode, state, compare, screenshots.snapshotter)
        AnimatedVisibility(
            visible = ui.controlsVisible && mode.showsActions,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            PlayerControls(
                showLoader = showLoader,
                ambient = ambient,
                component = component,
                modifier = Modifier.onFocusChanged { ui.controlsHaveFocus = it.hasFocus }.focusGroup(),
                transportFocus = ui.transportFocus,
                requestTransportFocus = ui.requestTransportFocus,
                onTransportFocused = { ui.requestTransportFocus = false },
                onScrubbingChanged = { ui.timelineActive = it },
                showRemaining = ui.showRemaining,
                onToggleTime = { ui.showRemaining = !ui.showRemaining },
                upscaleActive = activePreset.isEnabled,
                compare = compare.control,
                onOpenPanel = ui::openPanel,
                onScreenshotClick = if (screenshots.available) screenshots::take else null,
                onLockClick = if (screenLockSupported) component::lockScreen else null,
            )
        }

        PlayerFeedback(
            component = component,
            ui = ui,
            mode = mode,
            state = state,
            zoom = zoom,
            showsOriginal = compare.showsOriginal && compare.available,
            noticeShown = notice != null,
        )
        PlayerOffers(component, mode, state, screenshots)
        PlayerStatus(component, ui, mode, state, showLoader, notice)
        PlayerPanelLayer(
            component = component,
            ui = ui,
            mode = mode,
            state = state,
            stats = debugStats,
            presetId = selectedPresetId,
            activePreset = activePreset,
            compare = compare,
            zoom = zoom,
            ambient = ambient,
            onDiagnostics = previewReport,
            subtitleSearch = subtitleSearch,
        )
        if (!inPip) dialogs()
        PlayerLockLayer(component, ui, mode)
        if (!inPip) {
            if (ui.shortcutsVisible && !mode.locked) {
                PlayerShortcutsDialog(
                    seekStepSec = component.settings.seekStepSec.collectAsState().value,
                    fullscreenAvailable = fullscreen.mode != FullscreenMode.UNAVAILABLE,
                ) {
                    ui.shortcutsVisible = false
                }
            }
            PlaybackSessionUi(
                component = component,
                report = ui.report,
                onDismissReport = { ui.report = null },
                onDiagnostics = previewReport,
            )
        }
    }
}

@Composable
private fun PlayerVideo(component: PlayerComponent, snapshotter: VideoSnapshotter, zoom: ZoomController) {
    val subtitles by component.settings.subtitlePreferences.collectAsState()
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
}

@Composable
private fun BoxScope.PlayerPanelLayer(
    component: PlayerComponent,
    ui: PlayerScreenState,
    mode: PlayerScreenMode,
    state: PlayerState,
    stats: DebugStats,
    presetId: String,
    activePreset: UpscaleProfile,
    compare: UpscaleCompare,
    zoom: ZoomController,
    ambient: State<Color>,
    onDiagnostics: () -> Unit,
    subtitleSearch: @Composable () -> Unit,
) {
    val openSubtitleFile = rememberSubtitleFilePicker { uri, title ->
        component.engine.addExternalSubtitle(ExternalSubtitle(uri = uri, title = title))
        ui.openPanel()
    }
    AnimatedVisibility(
        visible = mode.panelOpen && !mode.inPip,
        enter = fadeIn(),
        exit = fadeOut(tween(180)),
        modifier = Modifier.align(Alignment.BottomCenter)
            .graphicsLayer { alpha = if (compare.showsOriginal) 0f else 1f },
    ) {
        val audioDelayMs by component.settings.audioDelayMs.collectAsState()
        val subtitles by component.settings.subtitlePreferences.collectAsState()
        PlaybackPanel(
            ambient = ambient,
            panelModifier = Modifier.animateEnterExit(
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(tween(210), targetOffsetY = { it }),
            ),
            component = component,
            state = state,
            stats = stats,
            category = ui.category.availableFor(state),
            presetId = presetId,
            presetName = activePreset.displayName(),
            compare = compare.control,
            onDiagnostics = onDiagnostics,
            onShowShortcuts = ui::showShortcuts,
            onCategory = { ui.category = it },
            audioDelayMs = audioDelayMs,
            subtitleDelayMs = subtitles.delayMs.toInt(),
            scale = zoom.value.scale,
            viewport = ui.viewport,
            onScale = zoom::setScale,
            onExternalSubtitleClick = openSubtitleFile,
            subtitleSearch = subtitleSearch,
            onDismiss = ui::closePanel,
        )
    }
}

@Composable
private fun rememberActivePreset(component: PlayerComponent, state: PlayerState): UpscaleProfile {
    val presets by component.upscale.presets.collectAsState()
    val liveShader by component.upscale.liveShader.collectAsState()
    return activePresetOf(presets, liveShader, state.activeUpscaleProfileId)
}

/** The up-next countdown waits longer for those who need more time to act. */
@Composable
private fun UpNextTimeoutEffect(component: PlayerComponent) {
    val timeouts = rememberPlayerTimeouts()
    SideEffect { component.queue.countdownMs = timeouts.notice(UP_NEXT_COUNTDOWN_MS) }
}

/** Enters PiP on backgrounding; returns whether the player is in it, where it shows the video only. */
@Composable
private fun rememberPlayerPip(component: PlayerComponent, state: PlayerState): Boolean {
    PipEffect(
        isPlaying = state.isPlaying,
        videoWidth = state.videoWidth,
        videoHeight = state.videoHeight,
        onPlay = component.engine::play,
        onPause = component.engine::pause,
    )
    val inPip = rememberIsInPip()
    var wasInPip by remember { mutableStateOf(inPip) }
    LaunchedEffect(inPip) {
        if (inPip != wasInPip) {
            wasInPip = inPip
            component.upscale.onPipModeChanged()
        }
    }
    return inPip
}

@Composable
private fun playerScreenMode(
    component: PlayerComponent,
    ui: PlayerScreenState,
    state: PlayerState,
    inPip: Boolean,
): PlayerScreenMode {
    val lock by component.screenLockState.collectAsState()
    val resumePosition by component.progress.resumePosition.collectAsState()
    val localNetworkDenied by component.localNetworkDenied.collectAsState()
    return PlayerScreenMode(
        inPip = inPip,
        locked = lock.locked,
        panelOpen = ui.panelVisible,
        dialogOpen = ui.report != null || ui.shortcutsVisible || resumePosition != null,
        interrupted = state.status == PlaybackStatus.ERROR || state.liveEnded ||
            state.waitsForLocalNetwork(localNetworkDenied),
    )
}

@Composable
private fun rememberZoomController(component: PlayerComponent, inPip: Boolean): ZoomController {
    val gestures by component.settings.gesturesEnabled.collectAsState()
    val pinch by component.settings.gestureZoom.collectAsState()
    val scope = rememberCoroutineScope()
    val zoom = remember(component.media, gestures, pinch, inPip) { ZoomController(scope) }
    DisposableEffect(zoom) { onDispose { zoom.clear() } }
    return zoom
}

/** The colour the controls take from the scene behind them. */
@Composable
private fun rememberPlayerTint(
    component: PlayerComponent,
    ui: PlayerScreenState,
    mode: PlayerScreenMode,
    state: PlayerState,
    compare: UpscaleCompare,
    snapshotter: VideoSnapshotter,
): State<Color> {
    val adaptive by component.settings.sceneAccent.collectAsState()
    val controlsShown = ui.controlsVisible && mode.showsActions
    return rememberSceneTint(
        sample = if (adaptive) snapshotter.sampleScene else null,
        visible = (controlsShown || mode.panelOpen) && !mode.inPip && !mode.dialogOpen && !compare.isOn,
        state = state,
    )
}

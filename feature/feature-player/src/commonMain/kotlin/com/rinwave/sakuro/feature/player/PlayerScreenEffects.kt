package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.key
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.rinwave.sakuro.core.model.LocalHosts
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.ui.rememberLocalNetworkAccess
import kotlinx.coroutines.delay

private const val CONTROLS_HIDE_DELAY_MS = 3500L
private const val INDICATOR_LINGER_MS = 600L
private const val LOADER_DELAY_MS = 300L
private const val SHORTCUT_FEEDBACK_LINGER_MS = 1_500L
private const val DISPLAY_NOTICE_MS = 5_000L

@Composable
internal fun rememberPlayerScreenState(component: PlayerComponent): PlayerScreenState {
    val ui = remember(component) { PlayerScreenState(component.playback) }
    // The screen can be rebuilt under a held finger while the player keeps running.
    DisposableEffect(ui) {
        onDispose {
            if (component.lifecycle.state != Lifecycle.State.DESTROYED) component.playback.stopSpeedBoost()
        }
    }
    return ui
}

/** Hides what goes away on its own and hands the keyboard back to the video. */
@Composable
internal fun PlayerScreenTimers(ui: PlayerScreenState, mode: PlayerScreenMode, playing: Boolean, comparing: Boolean) {
    LaunchedEffect(ui.shortcutFeedback) {
        if (ui.shortcutFeedback != null) {
            delay(SHORTCUT_FEEDBACK_LINGER_MS)
            ui.showFeedback(null)
        }
    }

    LaunchedEffect(mode.acceptsShortcuts, ui.controlsVisible) {
        if (mode.acceptsShortcuts && (!ui.controlsVisible || !ui.videoFocused)) ui.videoFocus.requestFocus()
    }

    LaunchedEffect(mode.locked) {
        if (mode.locked) ui.onLocked()
    }

    // Auto-hide controls during playback.
    val timeouts = rememberPlayerTimeouts()
    val controlsInUse = comparing || ui.controlsHaveFocus || mode.panelOpen || mode.dialogOpen || ui.timelineActive
    LaunchedEffect(ui.controlsVisible, playing, controlsInUse, timeouts.touchExploration) {
        val timeout = timeouts.controls(CONTROLS_HIDE_DELAY_MS) ?: return@LaunchedEffect
        if (ui.controlsVisible && playing && !controlsInUse) {
            delay(timeout)
            ui.controlsVisible = false
        }
    }

    // Keep the gesture indicator briefly after the finger is released.
    LaunchedEffect(ui.gestureEnds) {
        if (ui.gestureEnds > 0) {
            delay(INDICATOR_LINGER_MS)
            if (!ui.gestureActive) ui.gestureHud = null
        }
    }

    // Fade the double-tap badge after the tap series ends.
    LaunchedEffect(ui.doubleTapSeek?.key) {
        if (ui.doubleTapSeek != null) {
            delay(DOUBLE_TAP_LINGER_MS)
            ui.doubleTapSeek = null
        }
    }
}

/** A link shared from another app comes here without passing the Network screen, so the player asks for access. */
@Composable
internal fun LocalNetworkEffect(component: PlayerComponent) {
    val localNetwork = rememberLocalNetworkAccess()
    var wasBlocked by remember(component) { mutableStateOf(false) }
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
}

/** Why the picture is not processed the way the user asked, while it is worth telling. */
@Composable
internal fun rememberProcessingNotice(component: PlayerComponent, debugStats: DebugStats): ProcessingNotice? {
    val adaptiveDecision by component.upscale.adaptiveDecision.collectAsState()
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
    return processingNotice?.takeUnless {
        it is ProcessingNotice.DisplayLimited && it == expiredDisplayNotice
    }
}

/** Whether to show the loader: only after a moment, so that short stalls do not flash it. */
@Composable
internal fun delayedLoader(buffering: Boolean): Boolean {
    if (!buffering) return false
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADER_DELAY_MS)
        visible = true
    }
    return visible
}

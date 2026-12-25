package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.IntSize
import com.rinwave.sakuro.feature.player.hud.PlayerHud

/** What is open on the player screen and what the user is doing there; lives as long as the screen. */
@Stable
internal class PlayerScreenState(private val component: PlayerComponent) {
    var controlsVisible by mutableStateOf(true)
    var showRemaining by mutableStateOf(true)
    var timelineActive by mutableStateOf(false)
    var viewport by mutableStateOf(IntSize.Zero)

    var panelVisible by mutableStateOf(false)
        private set
    var category by mutableStateOf(PlaybackCategory.SUBTITLES)

    /** The diagnostic report being previewed. */
    var report by mutableStateOf<String?>(null)
    var shortcutsVisible by mutableStateOf(false)

    var gestureHud by mutableStateOf<PlayerHud?>(null)
    var gestureActive by mutableStateOf(false)
        private set

    /** Changes when a finger is lifted: from then on the readout lingers for a moment. */
    var gestureEnds by mutableStateOf(0)
        private set

    var doubleTapSeek by mutableStateOf<DoubleTapSeek?>(null)
    var shortcutFeedback by mutableStateOf<ShortcutFeedbackEvent?>(null)
        private set

    /** Playing faster while the finger is held. */
    var speedBoost by mutableStateOf(false)
        private set
    private var speedBeforeBoost = 1f

    val videoFocus = FocusRequester()
    val transportFocus = FocusRequester()
    var requestTransportFocus by mutableStateOf(false)
    var controlsHaveFocus by mutableStateOf(false)
    var videoFocused by mutableStateOf(false)

    fun toggleControls() {
        controlsVisible = !controlsVisible
    }

    fun openPanel(target: PlaybackCategory? = null) {
        if (target != null) category = target
        panelVisible = true
    }

    fun closePanel() {
        panelVisible = false
        controlsVisible = true
    }

    /** Leaves only the picture, for comparing it with the original. */
    fun showVideoOnly() {
        panelVisible = false
        controlsVisible = false
    }

    fun showReport(text: String) {
        panelVisible = false
        report = text
    }

    fun showShortcuts() {
        panelVisible = false
        shortcutsVisible = true
    }

    /** Locking clears everything tappable; touches then only bring up the unlock button. */
    fun onLocked() {
        showVideoOnly()
        report = null
        shortcutsVisible = false
        stopSpeedBoost()
    }

    fun onGestureStart() {
        gestureActive = true
    }

    fun onGestureEnd() {
        gestureActive = false
        gestureEnds++
    }

    /** PiP leaves no readout behind: the video itself moves away. */
    fun onPipGestureEnd() {
        gestureActive = false
        gestureHud = null
    }

    fun showFeedback(feedback: ShortcutFeedback?) {
        shortcutFeedback = feedback?.let { ShortcutFeedbackEvent(it, (shortcutFeedback?.sequence ?: 0) + 1) }
    }

    /** Seeks and shows how far; false when there is nowhere to go. */
    fun seekWithIndicator(seconds: Int, verticalFraction: Float): Boolean {
        val seek = component.engine.state.value.seekStep(doubleTapSeek, seconds, verticalFraction) ?: return false
        component.engine.seekTo(seek.targetMs)
        doubleTapSeek = seek
        return true
    }

    fun startSpeedBoost() {
        if (!speedBoost) speedBeforeBoost = component.engine.state.value.speed
        speedBoost = true
        component.engine.setSpeed(component.settings.longPressSpeed.value)
    }

    fun stopSpeedBoost() {
        if (!speedBoost) return
        speedBoost = false
        component.engine.setSpeed(speedBeforeBoost)
    }
}

/** [sequence] tells the same feedback shown twice apart, so that its timeout starts over. */
internal data class ShortcutFeedbackEvent(val feedback: ShortcutFeedback, val sequence: Int)

/** What the situation leaves on screen: PiP has room for the video only, a locked screen has nothing to tap. */
internal data class PlayerScreenMode(
    val inPip: Boolean,
    val locked: Boolean,
    val panelOpen: Boolean,
    val dialogOpen: Boolean,
    /** An error or a finished live stream covers the player with a choice. */
    val interrupted: Boolean,
) {
    val showsActions: Boolean get() = !locked && !inPip && !panelOpen
    val acceptsShortcuts: Boolean get() = showsActions && !interrupted && !dialogOpen
}

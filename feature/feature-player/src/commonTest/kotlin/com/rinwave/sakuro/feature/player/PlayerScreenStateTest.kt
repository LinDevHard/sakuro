package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.mutableStateOf
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerScreenStateTest {

    @Test
    fun lockingLeavesNothingToTap() = playerTest {
        open()
        val ui = PlayerScreenState(player.playback)
        ui.openPanel(PlaybackCategory.AUDIO)
        ui.report = "report"
        ui.shortcutsVisible = true

        ui.onLocked()

        assertFalse(ui.controlsVisible || ui.panelVisible || ui.shortcutsVisible)
        assertNull(ui.report)
    }

    @Test
    fun repeatedFeedbackIsANewEvent() = playerTest {
        open()
        val ui = PlayerScreenState(player.playback)
        ui.showFeedback(ShortcutFeedback.MUTED)
        val first = ui.shortcutFeedback
        ui.showFeedback(ShortcutFeedback.MUTED)

        assertNotEquals(first, ui.shortcutFeedback)
    }

    @Test
    fun aSeekWithNowhereToGoShowsNothing() = playerTest {
        open()
        engine.state.value =
            PlayerState(status = PlaybackStatus.READY, isSeekable = true, positionMs = 0, durationMs = 60_000)
        val ui = PlayerScreenState(player.playback)

        assertFalse(ui.seekWithIndicator(-10, verticalFraction = 0.5f))
        assertNull(ui.doubleTapSeek)
        assertTrue(ui.seekWithIndicator(10, verticalFraction = 0.5f))
        assertEquals(10_000L, ui.doubleTapSeek?.targetMs)
    }

    @Test
    fun comparisonReopensInTheMiddleAfterShowingTheWholeOriginal() {
        val available = mutableStateOf(true)
        var starts = 0
        val compare = UpscaleCompare(available) { starts++ }

        compare.control?.onShowOriginal?.invoke()
        assertEquals(1f, compare.engineSplit)
        compare.control?.onToggleSplit?.invoke()
        assertEquals(0f, compare.engineSplit)
        compare.control?.onToggleSplit?.invoke()
        assertEquals(0.5f, compare.engineSplit)
        compare.control?.onHoldOriginal?.invoke(true)
        assertEquals(1f, compare.engineSplit)
        assertFalse(compare.showsSplit)
        assertEquals(3, starts)

        available.value = false
        assertEquals(0f, compare.engineSplit)
        assertNull(compare.control)
    }
}

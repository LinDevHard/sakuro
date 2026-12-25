package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import com.rinwave.sakuro.feature.player.controls.SakuroSeekBar
import com.rinwave.sakuro.feature.player.controls.UpNextCard
import com.rinwave.sakuro.feature.player.controls.UpscaleCompareOverlay
import com.rinwave.sakuro.feature.player.gestures.VideoZoom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PlayerAccessibilityTest {

    @Test
    fun seekBarReportsItsPositionAndSeeksWithoutTouch() = runComposeUiTest {
        val seeks = mutableListOf<Long>()
        var position by mutableStateOf(25_000L)
        setContent {
            SakuroSeekBar(
                positionMs = position,
                durationMs = 100_000,
                bufferedMs = 0,
                onSeek = {
                    seeks += it
                    position = it
                },
                keyStepMs = 10_000,
            )
        }

        val bar = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        bar.assertContentDescriptionContains("0:25", substring = true)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(0.25f, 0f..1f, 99),
                ),
            )
        // Without a state text TalkBack reads the raw fraction.
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "25%"))
        bar.performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "0:50"))

        position = 60_000
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "60%"))

        bar.requestFocus()
        bar.performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionLeft)
        }
        assertEquals(listOf(50_000L, 70_000L, 60_000L), seeks)
    }

    @Test
    fun seekBarStaysQuietWhilePlaybackRuns() = runComposeUiTest {
        mainClock.autoAdvance = false
        val seeks = mutableListOf<Long>()
        var position by mutableStateOf(10_000L)
        setContent { SakuroSeekBar(position, 100_000, 0, onSeek = seeks::add, keyStepMs = 10_000) }
        val bar = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        fun assertState(text: String) =
            bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text))
        fun play(seconds: Int) = repeat(seconds * 2) {
            position += 500
            mainClock.advanceTimeBy(500)
        }

        play(seconds = 20)
        assertState("10%")
        bar.assertContentDescriptionContains("0:10", substring = true)

        // One step up from the reported 10 % moves on from the real 0:30.
        bar.performSemanticsAction(SemanticsActions.SetProgress) { it(0.11f) }
        assertEquals(listOf(31_000L), seeks)

        // The 30 s report came at about 0:40.
        play(seconds = 12)
        assertState("39%")

        play(seconds = 5)
        mainClock.advanceTimeBy(2_000)
        assertState("47%")
    }

    @Test
    fun seekBarKeysStopAtTheStart() = runComposeUiTest {
        val seeks = mutableListOf<Long>()
        setContent { SakuroSeekBar(3_000, 100_000, 0, onSeek = seeks::add, keyStepMs = 10_000) }

        val bar = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        bar.requestFocus()
        bar.performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(listOf(0L), seeks)
    }

    @Test
    fun controlsStayForScreenReadersAndFollowTheSystemTimeout() {
        assertNull(controlsTimeout(3_500, manager(10_000), touchExploration = true))
        assertEquals(10_000, controlsTimeout(3_500, manager(10_000), touchExploration = false))
        assertEquals(3_500, controlsTimeout(3_500, manager = null, touchExploration = false))
        assertNull(controlsTimeout(3_500, manager(Long.MAX_VALUE), touchExploration = false))
    }

    @Test
    fun noticesLeaveInTheEndButWaitForScreenReaders() {
        assertEquals(4_000, noticeTimeout(4_000, manager = null, touchExploration = false))
        assertEquals(20_000, noticeTimeout(4_000, manager(4_000), touchExploration = true))
        assertEquals(30_000, noticeTimeout(4_000, manager(30_000), touchExploration = true))
        assertEquals(120_000, noticeTimeout(4_000, manager(Long.MAX_VALUE), touchExploration = false))
    }

    @Test
    fun compareDividerIsASlider() = runComposeUiTest {
        var split by mutableStateOf(0.5f)
        setContent {
            UpscaleCompareOverlay(split, 1920, 1080, VideoZoom(), "Original", "Processed", { split = it }, onTap = {})
        }

        val divider = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        divider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(1f, split)
        divider.requestFocus()
        divider.performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(0.95f, split)
    }

    @Test
    fun compareButtonWorksByTouchKeyboardAndScreenReader() = runComposeUiTest {
        val events = mutableListOf<String>()
        val control = CompareControl(
            splitActive = false,
            onToggleSplit = { events += "toggle" },
            onHoldOriginal = { events += "hold $it" },
            onShowOriginal = { events += "original" },
        )
        setContent { CompareButton(control, gain = null, compact = true) }
        fun eventsOf(action: () -> Unit): List<String> {
            events.clear()
            action()
            waitForIdle()
            return events.toList()
        }

        val button = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        assertEquals(listOf("hold true", "hold false"), eventsOf { button.performTouchInput { longClick() } })
        assertEquals(
            listOf("original"),
            eventsOf { button.performSemanticsAction(SemanticsActions.OnLongClick) },
        )
        button.requestFocus()
        assertTrue("toggle" in eventsOf { button.performKeyInput { pressKey(Key.Enter) } })
    }

    @Test
    fun upNextCardAnnouncesTheTitleAndNotTheCountdown() = runComposeUiTest {
        setContent { UpNextCard("Episode 2", secondsLeft = 5, onPlay = {}, onCancel = {}) }
        mainClock.advanceTimeBy(1_000)

        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .assertTextContains("Episode 2", substring = true)
    }

    private fun manager(timeout: Long) = object : AccessibilityManager {
        override fun calculateRecommendedTimeoutMillis(
            originalTimeoutMillis: Long,
            containsIcons: Boolean,
            containsText: Boolean,
            containsControls: Boolean,
        ): Long = timeout
    }
}

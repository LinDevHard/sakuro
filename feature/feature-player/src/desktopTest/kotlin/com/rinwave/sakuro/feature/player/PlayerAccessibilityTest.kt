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
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import com.rinwave.sakuro.feature.player.controls.SakuroSeekBar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

        position = 51_000
        bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "51%"))

        bar.requestFocus()
        bar.performKeyInput {
            pressKey(Key.DirectionRight)
            pressKey(Key.DirectionLeft)
        }
        assertEquals(listOf(50_000L, 61_000L, 51_000L), seeks)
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

    private fun manager(timeout: Long) = object : AccessibilityManager {
        override fun calculateRecommendedTimeoutMillis(
            originalTimeoutMillis: Long,
            containsIcons: Boolean,
            containsText: Boolean,
            containsControls: Boolean,
        ): Long = timeout
    }
}

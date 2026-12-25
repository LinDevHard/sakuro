package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AccessibilitySemanticsTest {

    @Test
    fun sliderAnnouncesItsTitleAndValue() = runComposeUiTest {
        setContent { SakuroSlider("Font size", "20 sp", 20f, 12f..48f, onValueChange = {}) }

        onNodeWithContentDescription("Font size")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "20 sp"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
    }

    @Test
    fun dismissAreaTakesTapsButHasNoAccessibilityAction() = runComposeUiTest {
        var dismissed = 0
        setContent {
            Box(Modifier.size(200.dp)) {
                SakuroDismissArea({ dismissed++ }, Modifier.fillMaxSize().testTag("area"))
            }
        }

        onNodeWithTag("area")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
            .performTouchInput { click() }
        waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun dialogTextIsNotAButtonAndATapOnItKeepsTheDialogOpen() = runComposeUiTest {
        var closed = 0
        setContent { SakuroDialog("Title", Lucide.X, close = { closed++ }, compact = true) { Text("Body") } }

        onNodeWithText("Body")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
            .performTouchInput { click() }
        waitForIdle()
        assertEquals(0, closed)
    }

    @Test
    fun expanderTellsWhetherItIsOpen() = runComposeUiTest {
        var expanded by mutableStateOf(false)
        setContent { SakuroExpander("Appearance", expanded) { expanded = it } }

        val expander = onNodeWithText("Appearance")
        expander.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
            .performSemanticsAction(SemanticsActions.Expand)
        expander.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
            .performSemanticsAction(SemanticsActions.Collapse)
        waitForIdle()
        assertFalse(expanded)
    }

    @Test
    fun titlesAreHeadings() = runComposeUiTest {
        setContent {
            Column {
                SettingsTopBar("Screen", onBack = {})
                SettingsPanel("Panel", Lucide.X) {}
            }
            SakuroAlertDialog({}, { Text("Alert") }, { Text("Body") }, {}, {})
        }

        for (title in listOf("Screen", "Panel", "Alert")) {
            onNodeWithText(title).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }
    }

    @Test
    fun outlineStandsOutOnEverySurface() {
        for (surface in listOf(SakuroColors.Background, SakuroColors.Surface, SakuroColors.SurfaceElevated)) {
            val ratio = (SakuroColors.Outline.luminance() + 0.05f) / (surface.luminance() + 0.05f)
            assertTrue(ratio >= 3f, "contrast $ratio")
        }
    }

    @Test
    fun announcementChangesItsTextAfterItAppears() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Text("Saved", Modifier.testTag("notice").announced("Screenshot saved")) }

        val notice = onNodeWithTag("notice")
        notice.assertTextEquals("")
        mainClock.advanceTimeBy(1_000)
        notice.assertTextEquals("Screenshot saved")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }
}

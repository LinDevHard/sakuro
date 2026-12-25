package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroTheme
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.core.player.PlayerState
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CategoryTabsTest {
    private val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private var category by mutableStateOf(PlaybackCategory.VIDEO)

    @Test
    fun spareRoomIsSharedAndOverflowKeepsTheNaturalWidths() {
        assertEquals(listOf(60.dp, 90.dp), fitTabs(listOf(50.dp, 80.dp), 150.dp))
        assertEquals(listOf(50.dp, 80.dp), fitTabs(listOf(50.dp, 80.dp), 100.dp))
    }

    @Test
    fun onlyHiddenTabsFadeTheEdge() {
        assertTrue(edgeAlpha(hidden = 1, fade = 100f) > 0.95f, "rounding must not dim a row that fits")
        assertEquals(0f, edgeAlpha(hidden = 200, fade = 100f))
    }

    @Test
    fun allSixTabsFitOnAPhone() {
        for (language in listOf("en", "ru", "ja")) {
            withLocale(language) {
                runComposeUiTest {
                    showTabs(width = 360.dp, fontScale = 1f)
                    snapshot("$language-360")
                    val bounds = tabBounds()
                    assertEquals(6, bounds.size)
                    assertTrue(bounds.last().right <= 360.dp, "$language: ${bounds.last().right}")
                }
            }
        }
    }

    @Test
    fun largeTextScrollsToTheSelectedTab() = withLocale("ru") {
        runComposeUiTest {
            showTabs(width = 360.dp, fontScale = 2f)
            snapshot("ru-360-font2-start")
            assertTrue(tabBounds().last().right > 360.dp)
            category = PlaybackCategory.MORE
            waitForIdle()
            snapshot("ru-360-font2-end")
            assertTrue(tabBounds().last().right <= 360.dp)
        }
    }

    private fun ComposeUiTest.showTabs(width: Dp, fontScale: Float) = setContent {
        CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
            SakuroTheme {
                Box(Modifier.testTag("row").width(width).background(SakuroColors.Surface)) {
                    CategoryTabs(false, category, PlayerState(chapters = listOf(Chapter(0, "One"))), "") {}
                }
            }
        }
    }

    private fun ComposeUiTest.tabBounds() = onAllNodes(tab).let { nodes ->
        List(nodes.fetchSemanticsNodes().size) { nodes[it].getUnclippedBoundsInRoot() }
    }

    /** Set SAKURO_TAB_SHOTS to a folder to look at the rows. */
    private fun ComposeUiTest.snapshot(name: String) {
        val folder = System.getenv("SAKURO_TAB_SHOTS") ?: return
        ImageIO.write(onNodeWithTag("row").captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }

    private fun withLocale(language: String, block: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(language))
        try {
            block()
        } finally {
            Locale.setDefault(previous)
        }
    }
}

package com.rinwave.sakuro.feature.player

import androidx.compose.ui.input.key.Key
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerShortcutsTest {
    @Test
    fun fixedSeekDoesNotUseTheConfiguredStep() {
        assertEquals(-15, shortcutFor(Key.J, false, 30)?.seekSeconds)
        assertEquals(15, shortcutFor(Key.L, false, 5)?.seekSeconds)
    }

    @Test
    fun arrowsAndSpaceRequireVideoFocus() {
        assertNull(shortcutFor(Key.DirectionLeft, false, 30))
        assertNull(shortcutFor(Key.Spacebar, false, 30))
        assertEquals(-30, shortcutFor(Key.DirectionLeft, true, 30)?.seekSeconds)
        assertEquals(5, shortcutFor(Key.DirectionRight, true, 5)?.seekSeconds)
        assertEquals(ShortcutCommand.PLAY_PAUSE, shortcutFor(Key.Spacebar, true, 5)?.command)
        assertEquals(ShortcutCommand.PLAY_PAUSE, shortcutFor(Key.K, false, 5)?.command)
    }

    @Test
    fun dpadArrowsAreAvailableForNavigation() {
        assertNull(shortcutFor(Key.DirectionLeft, true, 15, fromDpad = true))
        assertNull(shortcutFor(Key.DirectionRight, true, 15, fromDpad = true))
    }

    @Test
    fun relativeSeekClampsAtBothEndsAndSkipsUnseekableLivePlayback() {
        val video = PlayerState(positionMs = 10_000, durationMs = 20_000)
        assertEquals(0L, video.relativeSeekTarget(-15))
        assertEquals(20_000L, video.relativeSeekTarget(15))
        assertNull(video.copy(isLive = true, isSeekable = false).relativeSeekTarget(15))
    }

    @Test
    fun fullscreenRequiresPlatformSupportButMuteAndSubtitlesDoNot() {
        assertEquals(ShortcutCommand.MUTE, shortcutFor(Key.M, false, 15)?.command)
        assertEquals(ShortcutCommand.SUBTITLES, shortcutFor(Key.C, false, 15)?.command)
        assertNull(shortcutFor(Key.F, true, 15))
        assertEquals(
            ShortcutCommand.FULLSCREEN,
            shortcutFor(Key.F, true, 15, fullscreenMode = FullscreenMode.WINDOWED)?.command,
        )
    }

    @Test
    fun subtitlesRestoreThePreviousTrackThenFallBackToThePreferredLanguage() {
        val english = TrackInfo("en", TrackType.SUBTITLE, "English", language = "en")
        val spanish = TrackInfo("es", TrackType.SUBTITLE, "Spanish", language = "es")
        val tracks = listOf(english, spanish)
        assertEquals("es", subtitleToEnable(tracks, previousId = "es", preferredLanguage = "en")?.id)
        assertEquals("es", subtitleToEnable(tracks, previousId = "removed", preferredLanguage = "es")?.id)
        assertEquals("en", subtitleToEnable(tracks, previousId = null, preferredLanguage = "")?.id)
        assertNull(subtitleToEnable(emptyList(), previousId = null, preferredLanguage = "en"))
    }

    @Test
    fun escapeIsOnlyHandledWhenFullscreenCanBeExited() {
        assertNull(shortcutFor(Key.Escape, true, 15, fullscreenMode = FullscreenMode.WINDOWED))
        assertEquals(
            ShortcutCommand.EXIT_FULLSCREEN,
            shortcutFor(Key.Escape, false, 15, fullscreenMode = FullscreenMode.FULLSCREEN)?.command,
        )
    }

    @Test
    fun everyKeyInHelpHasOneMatchingCommand() {
        val rows = shortcutHelp(fullscreenAvailable = true)
        val keys = rows.flatMap { row -> row.keys.map { it.key } }
        assertEquals(keys.size, keys.toSet().size)
        for (row in rows) {
            for (binding in row.keys) {
                assertEquals(
                    row.command,
                    shortcutFor(binding.key, true, 15, fullscreenMode = FullscreenMode.FULLSCREEN)?.command,
                )
            }
        }
    }

    @Test
    fun helpHidesFullscreenKeysWhenPlatformDoesNotSupportFullscreen() {
        val allKeys = shortcutHelp(fullscreenAvailable = true).flatMap { row -> row.keys.map { it.key } }
        val supported = shortcutHelp(fullscreenAvailable = false).flatMap { row -> row.keys.map { it.key } }
        assertEquals(listOf(Key.F, Key.Escape), allKeys - supported.toSet())
    }
}

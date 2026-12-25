package com.rinwave.sakuro.feature.player

import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.lifecycle.stop
import com.rinwave.sakuro.core.ui.PipBridge
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** PiP exists only on Android: a paused activity with a playing video. */
class PlayerPipTest {

    @AfterTest
    fun tearDown() = PipBridge.onPipModeChanged(false)

    @Test
    fun enteringPipKeepsPlayingAndClosingItsWindowStops() = playerTest {
        settings.setBackgroundPlayback(true)
        open()
        playing()
        PipBridge.onPipModeChanged(true)

        assertEquals(emptyList(), engine.during { lifecycle.pause() })
        assertEquals(listOf("pause"), engine.during { lifecycle.stop() })
    }

    @Test
    fun expandingPipBackLeavesTheVideoPlaying() = playerTest {
        settings.setBackgroundPlayback(false)
        open()
        playing()
        PipBridge.onPipModeChanged(true)

        assertEquals(emptyList(), engine.during { lifecycle.pause() })
        PipBridge.onPipModeChanged(false)
        assertEquals(emptyList(), engine.during { lifecycle.resume() })
    }
}

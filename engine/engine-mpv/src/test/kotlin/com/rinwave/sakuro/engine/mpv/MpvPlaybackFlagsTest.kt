package com.rinwave.sakuro.engine.mpv

import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MpvPlaybackFlagsTest {

    private val loaded = MpvPlaybackFlags(fileLoaded = true, paused = false)

    @Test
    fun `flags leave the state alone until the file is loaded`() {
        val state = PlayerState(status = PlaybackStatus.ERROR)
        assertEquals(state, MpvPlaybackFlags(paused = false, eofReached = true).applyTo(state))
    }

    @Test
    fun `a loaded file plays unless paused`() {
        val playing = loaded.applyTo(PlayerState())
        assertEquals(PlaybackStatus.READY, playing.status)
        assertTrue(playing.isPlaying)
        assertFalse(loaded.copy(paused = true).applyTo(PlayerState()).isPlaying)
    }

    @Test
    fun `an empty cache is buffering`() {
        val state = loaded.copy(pausedForCache = true).applyTo(PlayerState())
        assertEquals(PlaybackStatus.BUFFERING, state.status)
        assertFalse(state.isPlaying)
    }

    @Test
    fun `the end wins over buffering`() {
        val state = loaded.copy(pausedForCache = true, eofReached = true).applyTo(PlayerState())
        assertEquals(PlaybackStatus.ENDED, state.status)
        assertFalse(state.isPlaying)
    }
}

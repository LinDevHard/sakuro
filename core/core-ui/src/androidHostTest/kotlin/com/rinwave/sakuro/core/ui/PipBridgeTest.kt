package com.rinwave.sakuro.core.ui

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PipBridgeTest {

    private val leaving = Any()
    private val entering = Any()
    private val playing = PipBridge.Request(playing = true, videoWidth = 1920, videoHeight = 1080)
    private val stopped = PipBridge.Request(playing = false, videoWidth = 640, videoHeight = 480)

    @AfterTest
    fun tearDown() {
        PipBridge.release(leaving)
        PipBridge.release(entering)
    }

    @Test
    fun leavingThePlayerTurnsPipOff() {
        PipBridge.claim(leaving)
        PipBridge.update(leaving, playing)
        assertEquals(playing, PipBridge.request.value)

        PipBridge.release(leaving)

        assertNull(PipBridge.request.value)
    }

    @Test
    fun aReplacedPlayerNeitherChangesNorDropsTheRequestOfTheNextOne() {
        PipBridge.claim(leaving)
        PipBridge.update(leaving, stopped)
        PipBridge.claim(entering)
        PipBridge.update(entering, playing)

        PipBridge.update(leaving, stopped)
        PipBridge.release(leaving)

        assertEquals(playing, PipBridge.request.value)
    }
}

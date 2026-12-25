package com.rinwave.sakuro.engine.mpv

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleaseGateTest {

    private val gate = ReleaseGate()

    @Test
    fun `reads pass until the release`() {
        assertEquals("value", gate.read { "value" })
        assertFalse(gate.isReleased)
    }

    @Test
    fun `nothing is read after the release`() {
        gate.release()
        assertTrue(gate.isReleased)
        assertNull(gate.read<String> { error("the native player is gone") })
    }

    @Test
    fun `only the first release counts`() {
        assertTrue(gate.release())
        assertFalse(gate.release())
    }

    @Test
    fun `the release waits for the read in progress`() {
        val reading = CountDownLatch(1)
        val finishRead = CountDownLatch(1)
        val readFinished = AtomicBoolean(false)
        val finishedBeforeRelease = AtomicBoolean(false)
        val reader = thread {
            gate.read {
                reading.countDown()
                finishRead.await(5, TimeUnit.SECONDS)
                readFinished.set(true)
            }
        }
        assertTrue(reading.await(5, TimeUnit.SECONDS))
        val releaser = thread {
            gate.release()
            finishedBeforeRelease.set(readFinished.get())
        }

        releaser.join(100)
        assertTrue(releaser.isAlive, "released during a read")
        finishRead.countDown()
        reader.join(5_000)
        releaser.join(5_000)

        assertTrue(finishedBeforeRelease.get())
    }
}

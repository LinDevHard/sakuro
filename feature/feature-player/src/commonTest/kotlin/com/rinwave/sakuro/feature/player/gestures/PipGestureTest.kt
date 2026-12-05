package com.rinwave.sakuro.feature.player.gestures

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClassifyGestureTest {

    private val width = 900f
    private val slop = 10f
    private val withPip = PlayerGestureConfig(pip = true)

    private fun classify(config: PlayerGestureConfig, downX: Float, pan: Offset, pointers: Int = 1) =
        classifyGesture(config, pointers, downX / width, pan, slop)

    @Test
    fun `a downward swipe in the middle third enters PiP`() {
        assertEquals(GestureKind.PIP, classify(withPip, downX = 450f, pan = Offset(0f, 40f)))
    }

    @Test
    fun `an upward swipe in the middle third still drives the level of its half`() {
        assertEquals(GestureKind.LEVEL, classify(withPip, downX = 400f, pan = Offset(0f, -40f)))
    }

    @Test
    fun `a downward swipe at the sides stays a level swipe`() {
        assertEquals(GestureKind.LEVEL, classify(withPip, downX = 100f, pan = Offset(0f, 40f)))
        assertEquals(GestureKind.LEVEL, classify(withPip, downX = 800f, pan = Offset(0f, 40f)))
    }

    @Test
    fun `with PiP off the middle third belongs to brightness and volume`() {
        assertEquals(GestureKind.LEVEL, classify(PlayerGestureConfig(), downX = 450f, pan = Offset(0f, 40f)))
    }

    @Test
    fun `a disabled level gesture is not classified`() {
        val config = PlayerGestureConfig(brightness = false, pip = true)
        assertNull(classify(config, downX = 100f, pan = Offset(0f, 40f)))
        assertEquals(GestureKind.PIP, classify(config, downX = 450f, pan = Offset(0f, 40f)))
    }

    @Test
    fun `horizontal and two-finger gestures are unchanged`() {
        assertEquals(GestureKind.SEEK, classify(withPip, downX = 450f, pan = Offset(40f, 5f)))
        assertEquals(GestureKind.PINCH, classify(withPip, downX = 450f, pan = Offset(0f, 40f), pointers = 2))
    }

    @Test
    fun `nothing is decided inside the slop`() {
        assertNull(classify(withPip, downX = 450f, pan = Offset(0f, 5f)))
    }
}

class PipSwipeSessionTest {

    @Test
    fun `arms after a fifth of the height`() {
        val session = PipSwipeSession(heightPx = 1000f)
        assertFalse(session.isArmed(199f))
        assertTrue(session.isArmed(200f))
    }

    @Test
    fun `higher sensitivity arms sooner`() {
        assertTrue(PipSwipeSession(heightPx = 1000f, sensitivity = 2f).isArmed(100f))
    }

    @Test
    fun `dragging back up disarms`() {
        assertFalse(PipSwipeSession(heightPx = 1000f).isArmed(-50f))
    }
}

class EdgeLatchTest {

    @Test
    fun `fires once per rising edge`() {
        val latch = EdgeLatch()
        assertFalse(latch.update(false))
        assertTrue(latch.update(true))
        assertFalse(latch.update(true))
        assertFalse(latch.update(false))
        assertTrue(latch.update(true))
    }

    @Test
    fun `stays quiet when starting at a bound`() {
        val latch = EdgeLatch(initial = true)
        assertFalse(latch.update(true))
    }
}

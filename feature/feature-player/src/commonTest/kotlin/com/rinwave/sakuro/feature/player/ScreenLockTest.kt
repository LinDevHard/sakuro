package com.rinwave.sakuro.feature.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenLockTest {

    private val lock = ScreenLock()

    @Test
    fun `starts unlocked`() {
        assertFalse(lock.isLocked)
    }

    @Test
    fun `locking shows the unlock hint once`() {
        lock.lock()
        assertTrue(lock.isLocked)
        assertEquals(1, lock.state.value.hintKey)
        lock.lock()
        assertEquals(1, lock.state.value.hintKey)
    }

    @Test
    fun `each blocked input brings the hint back`() {
        lock.lock()
        lock.onBlockedInput()
        lock.onBlockedInput()
        assertEquals(3, lock.state.value.hintKey)
    }

    @Test
    fun `input while unlocked does not touch the hint`() {
        lock.onBlockedInput()
        assertEquals(0, lock.state.value.hintKey)
    }

    @Test
    fun `unlock releases the lock`() {
        lock.lock()
        lock.unlock()
        assertFalse(lock.isLocked)
        lock.onBlockedInput()
        assertEquals(1, lock.state.value.hintKey)
    }
}

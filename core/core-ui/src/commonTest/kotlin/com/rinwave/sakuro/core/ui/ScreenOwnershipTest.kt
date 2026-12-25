package com.rinwave.sakuro.core.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenOwnershipTest {

    private val ownership = ScreenOwnership()
    private val leaving = Any()
    private val entering = Any()

    @Test
    fun theOnlyScreenResetsTheWindowWhenItLeaves() {
        ownership.claim(leaving)

        assertTrue(ownership.release(leaving))
        assertFalse(ownership.isHeldBy(leaving))
    }

    @Test
    fun aReplacedScreenLeavesTheWindowToItsSuccessor() {
        ownership.claim(leaving)
        ownership.claim(entering)

        assertFalse(ownership.isHeldBy(leaving))
        assertFalse(ownership.release(leaving))
        assertTrue(ownership.isHeldBy(entering))
        assertTrue(ownership.release(entering))
    }
}

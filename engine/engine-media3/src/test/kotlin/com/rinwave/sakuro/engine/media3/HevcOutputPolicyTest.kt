package com.rinwave.sakuro.engine.media3

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HevcOutputPolicyTest {
    @Test fun sustainedDropsTriggerOneSwitch() {
        val policy = HevcOutputPolicy()
        repeat(2) {
            repeat(12) { assertFalse(policy.record(dropped = true)) }
            repeat(11) { assertFalse(policy.record(dropped = false)) }
            assertTrue(policy.record(dropped = false) == (it == 1))
        }
        repeat(96) { assertFalse(policy.record(dropped = true)) }
    }

    @Test fun isolatedDropsAndSeekDoNotTriggerSwitch() {
        val policy = HevcOutputPolicy()
        repeat(24) { assertFalse(policy.record(dropped = true)) }
        policy.resetWindow()
        repeat(24) { assertFalse(policy.record(dropped = true)) }
        repeat(24) { assertFalse(policy.record(dropped = it < 3)) }
        repeat(24) { assertFalse(policy.record(dropped = true)) }
    }
}

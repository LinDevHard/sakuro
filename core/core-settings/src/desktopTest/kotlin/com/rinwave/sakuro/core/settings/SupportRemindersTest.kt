package com.rinwave.sakuro.core.settings

import com.russhwolf.settings.PreferencesSettings
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class SupportRemindersTest {
    private var day = 0

    @Test
    fun repeatedSessionsCountOnceAndCooldownSurvivesRestart() = withStorage { storage ->
        val reminders = reminders(storage)
        repeat(4) {
            repeat(10) { reminders.recordViewing() }
            assertFalse(reminders.takeInvitation())
            day++
        }
        reminders.recordViewing()
        assertTrue(reminders.takeInvitation())
        assertFalse(reminders.takeInvitation())

        val restored = reminders(storage)
        repeat(59) {
            day++
            restored.recordViewing()
            assertFalse(restored.takeInvitation())
        }
        day++
        restored.recordViewing()
        assertTrue(restored.takeInvitation())
    }

    @Test
    fun noPromptOnLaunchOrAfterOptOut() = withStorage { storage ->
        val reminders = reminders(storage)
        repeat(5) {
            day++
            reminders.recordViewing()
        }
        val restarted = reminders(storage)
        assertFalse(restarted.takeInvitation())
        restarted.disable()
        val disabled = reminders(storage)
        repeat(100) {
            day++
            disabled.recordViewing()
            assertFalse(disabled.takeInvitation())
        }
    }

    @Test
    fun openingSupportPostponesAndRequiresFreshViewingDays() = withStorage { storage ->
        val reminders = reminders(storage)
        repeat(5) {
            day++
            reminders.recordViewing()
        }
        reminders.postpone()
        assertFalse(reminders.takeInvitation())
        day += 90
        repeat(4) {
            reminders.recordViewing()
            assertFalse(reminders.takeInvitation())
            day++
        }
        reminders.recordViewing()
        assertTrue(reminders.takeInvitation())
    }

    private fun reminders(storage: PreferencesSettings) = SupportReminders(storage) { day.days.inWholeMilliseconds }

    private fun withStorage(test: (PreferencesSettings) -> Unit) {
        val node = Preferences.userRoot().node("sakuro-test-${UUID.randomUUID()}")
        try {
            test(PreferencesSettings(node))
        } finally {
            node.removeNode()
        }
    }
}

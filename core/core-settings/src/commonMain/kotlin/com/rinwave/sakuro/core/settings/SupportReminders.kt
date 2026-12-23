package com.rinwave.sakuro.core.settings

import com.russhwolf.settings.Settings
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class SupportReminders internal constructor(
    private val storage: Settings,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    // Never carry a pending invitation across app launches.
    private var pending = false

    fun recordViewing() {
        val time = now()
        if (storage.getBoolean(DISABLED, false) || time < storage.getLong(NEXT_VIEW, 0)) return
        storage.putLong(NEXT_VIEW, time + 1.days.inWholeMilliseconds)
        val count = (storage.getInt(VIEWS, 0) + 1).coerceAtMost(REQUIRED_VIEWS)
        storage.putInt(VIEWS, count)
        pending = count == REQUIRED_VIEWS && time >= storage.getLong(NEXT_PROMPT, 0)
    }

    fun takeInvitation(): Boolean {
        if (!pending) return false
        postpone()
        return true
    }

    fun postpone() {
        pending = false
        storage.putInt(VIEWS, 0)
        storage.putLong(NEXT_PROMPT, now() + 60.days.inWholeMilliseconds)
    }

    fun disable() {
        pending = false
        storage.putBoolean(DISABLED, true)
    }

    private companion object {
        const val REQUIRED_VIEWS = 5
        const val DISABLED = "support.disabled"
        const val NEXT_VIEW = "support.nextView"
        const val NEXT_PROMPT = "support.nextPrompt"
        const val VIEWS = "support.views"
    }
}

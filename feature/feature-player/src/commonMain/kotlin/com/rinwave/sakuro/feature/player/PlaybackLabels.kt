package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.designsystem.formatTime

internal fun durationLabel(duration: Long, position: Long, remaining: Boolean): String =
    if (remaining && duration > 0) {
        "−" + formatTime(duration - position.coerceIn(0, duration))
    } else {
        formatTime(duration)
    }

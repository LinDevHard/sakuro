package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.AccessibilityManager

/** Whether a screen reader explores the screen by touch (TalkBack). Always false on desktop. */
@Composable
internal expect fun rememberTouchExploration(): Boolean

/**
 * How long tappable UI stays before it hides on its own: [baseMs], longer when the system asks for more
 * time to act, or null (never) for a screen reader, whose user cannot find controls that are gone.
 */
internal fun controlsTimeout(baseMs: Long, manager: AccessibilityManager?, touchExploration: Boolean): Long? {
    if (touchExploration) return null
    val timeout = manager?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = baseMs,
        containsIcons = true,
        containsText = true,
        containsControls = true,
    ) ?: baseMs
    return timeout.takeIf { it != Long.MAX_VALUE }
}

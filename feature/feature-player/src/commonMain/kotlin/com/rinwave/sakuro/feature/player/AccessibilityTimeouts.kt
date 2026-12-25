package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager

/** Whether a screen reader explores the screen by touch (TalkBack). Always false on desktop. */
@Composable
internal expect fun rememberTouchExploration(): Boolean

/** [controlsTimeout] and [noticeTimeout] with the settings of this device. */
internal class PlayerTimeouts(private val manager: AccessibilityManager?, val touchExploration: Boolean) {
    fun controls(baseMs: Long): Long? = controlsTimeout(baseMs, manager, touchExploration)
    fun notice(baseMs: Long): Long = noticeTimeout(baseMs, manager, touchExploration)
}

@Composable
internal fun rememberPlayerTimeouts(): PlayerTimeouts =
    PlayerTimeouts(LocalAccessibilityManager.current, rememberTouchExploration())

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

/** The same for a notice with an action. It always leaves in the end, but a screen reader gets time to reach it. */
internal fun noticeTimeout(baseMs: Long, manager: AccessibilityManager?, touchExploration: Boolean): Long {
    val timeout = controlsTimeout(baseMs, manager, touchExploration = false) ?: MAX_NOTICE_MS
    val atLeast = if (touchExploration) SCREEN_READER_NOTICE_MS else baseMs
    return timeout.coerceIn(atLeast, MAX_NOTICE_MS)
}

private const val SCREEN_READER_NOTICE_MS = 20_000L
private const val MAX_NOTICE_MS = 120_000L

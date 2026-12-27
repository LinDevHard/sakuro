package com.rinwave.sakuro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Picture-in-Picture (docs/product/features.md §3 "swipe down — PiP/minimize"):
 * on Android the player goes into PiP when the app is minimized during
 * playback (auto-enter on 12+, onUserLeaveHint earlier) and on a swipe down
 * in the middle third of the player ([rememberPipEntry]). Desktop — no-op.
 */

/**
 * While the composition is active, reports the player state for PiP to the platform:
 * whether video is playing (we enter PiP only during playback) and its size
 * (the PiP window aspect), and [videoBounds], where the picture is in the window, so
 * that it shrinks into PiP from its place. Outside the player screen, PiP is not enabled.
 */
@Composable
expect fun PipEffect(
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    videoBounds: IntRect?,
    onPlay: () -> Unit,
    onPause: () -> Unit,
)

/** Whether the activity is in PiP mode now (in PiP we draw video only). */
@Composable
expect fun rememberIsInPip(): Boolean

/**
 * A PiP-state snapshot outside the composition — for lifecycle callbacks
 * (onPause when entering PiP must not stop playback;
 * the system sends onPictureInPictureModeChanged before onPause).
 */
expect fun isInPipNow(): Boolean

/**
 * Enters PiP on demand (the swipe-down gesture); null where the platform or the
 * device has no PiP, so the caller can leave the gesture off.
 */
@Composable
expect fun rememberPipEntry(): (() -> Unit)?

/** Where a [video] scaled to fit is drawn inside this rectangle; null while either size is unknown. */
fun IntRect.fit(video: IntSize): IntRect? {
    if (isEmpty || video.width <= 0 || video.height <= 0) return null
    val scale = minOf(width.toFloat() / video.width, height.toFloat() / video.height)
    val fitted = IntSize((video.width * scale).roundToInt(), (video.height * scale).roundToInt())
    return IntRect(topLeft + IntOffset((width - fitted.width) / 2, (height - fitted.height) / 2), fitted)
}

package com.rinwave.sakuro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntRect

/** Desktop: there is no system PiP — a normal window is "on top" anyway. */
@Composable
actual fun PipEffect(
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    videoBounds: IntRect?,
    onPlay: () -> Unit,
    onPause: () -> Unit,
) = Unit

@Composable
actual fun rememberIsInPip(): Boolean = false

actual fun isInPipNow(): Boolean = false

@Composable
actual fun rememberPipEntry(): (() -> Unit)? = null

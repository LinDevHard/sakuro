package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.rinwave.sakuro.core.ui.ScreenshotStore
import com.rinwave.sakuro.core.ui.VideoSnapshotter
import com.rinwave.sakuro.core.ui.rememberScreenshotStore
import com.rinwave.sakuro.feature.player.controls.ScreenshotResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SCREENSHOT_NOTICE_MS = 4_000L

/** Screenshots: the renderer registers a frame capture; the store saves to the gallery. */
@Stable
internal class PlayerScreenshots(
    private val component: PlayerComponent,
    val snapshotter: VideoSnapshotter,
    private val store: ScreenshotStore,
    private val scope: CoroutineScope,
) {
    var result by mutableStateOf<ScreenshotResult?>(null)
    private var busy = false

    val available: Boolean get() = snapshotter.available && store.supported

    fun take() {
        if (busy) return
        busy = true
        val baseName = screenshotBaseName(component.media.title, component.playback.state.value.positionMs)
        scope.launch {
            val image = snapshotter.capture()
            val uri = image?.let { store.save(it, baseName) }
            result = if (image != null && uri != null) ScreenshotResult.Saved(uri, image) else ScreenshotResult.Failed
            busy = false
        }
    }

    fun share(uri: String) = store.share(uri)
}

@Composable
internal fun rememberPlayerScreenshots(component: PlayerComponent): PlayerScreenshots {
    val store = rememberScreenshotStore()
    val scope = rememberCoroutineScope()
    val screenshots = remember(component, store) { PlayerScreenshots(component, VideoSnapshotter(), store, scope) }
    val timeouts = rememberPlayerTimeouts()
    LaunchedEffect(screenshots.result) {
        if (screenshots.result != null) {
            delay(timeouts.notice(SCREENSHOT_NOTICE_MS))
            screenshots.result = null
        }
    }
    return screenshots
}

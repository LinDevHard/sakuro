package com.rinwave.sakuro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rinwave.sakuro.core.model.ScaleMode
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.PlayerEngine

/**
 * The current engine's video surface, drawn by the matching registered
 * [VideoSurfaceRenderer]. Engines without one (the desktop FakePlayerEngine)
 * get the synthetic [FakeVideoSurface] (docs/architecture.md §3.2).
 * [scaleMode] — the base frame scaling mode before interactive zoom (docs/product/features.md §3.1).
 */
@Composable
fun VideoSurface(
    engine: PlayerEngine,
    scaleMode: ScaleMode,
    modifier: Modifier,
    subtitles: SubtitlePreferences = SubtitlePreferences(),
) {
    val renderer = LocalVideoSurfaceRenderers.current.rendererFor(engine)
    if (renderer != null) {
        renderer.Render(engine, scaleMode, subtitles, modifier)
    } else {
        FakeVideoSurface(engine, modifier)
    }
}

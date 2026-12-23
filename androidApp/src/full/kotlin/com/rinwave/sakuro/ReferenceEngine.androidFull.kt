package com.rinwave.sakuro

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import com.rinwave.sakuro.core.model.ScaleMode
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.core.ui.LocalVideoSnapshotter
import com.rinwave.sakuro.core.ui.VideoSurfaceRenderer
import com.rinwave.sakuro.core.ui.captureFrame
import com.rinwave.sakuro.core.ui.sampleScenePixels
import com.rinwave.sakuro.engine.mpv.MpvEngineFactory
import com.rinwave.sakuro.engine.mpv.MpvPlayerEngine
import com.rinwave.sakuro.engine.mpv.MpvScaleMode

internal fun referenceEngineFactories(context: Context): List<PlayerEngineFactory> =
    listOf(MpvEngineFactory(context))

internal fun referenceSurfaceRenderers(): List<VideoSurfaceRenderer> = listOf(MpvSurfaceRenderer())

/** libmpv draws into a plain SurfaceView; mpv renders subtitles itself. */
private class MpvSurfaceRenderer : VideoSurfaceRenderer {

    override fun canRender(engine: PlayerEngine): Boolean = engine is MpvPlayerEngine

    @Composable
    override fun Render(
        engine: PlayerEngine,
        scaleMode: ScaleMode,
        subtitles: SubtitlePreferences,
        modifier: Modifier,
    ) {
        val mpv = engine as MpvPlayerEngine
        var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
        val snapshotter = LocalVideoSnapshotter.current
        surfaceView?.let { view ->
            DisposableEffect(view, snapshotter) {
                val unregister = snapshotter?.register(sample = { view.sampleScenePixels() }) {
                    view.captureFrame()?.asImageBitmap()
                }
                onDispose { unregister?.invoke() }
            }
        }
        AndroidView(
            factory = {
                SurfaceView(it).also { view -> surfaceView = view }.apply {
                    keepScreenOn = true
                    holder.addCallback(
                        object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) = mpv.attachSurface(holder)

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                mpv.resizeSurface(width, height)
                            }

                            override fun surfaceDestroyed(holder: SurfaceHolder) = mpv.detachSurface()
                        },
                    )
                }
            },
            update = { mpv.setScaleMode(scaleMode.toMpvScaleMode()) },
            modifier = modifier,
        )
    }
}

private fun ScaleMode.toMpvScaleMode(): MpvScaleMode = when (this) {
    ScaleMode.FIT -> MpvScaleMode.FIT
    ScaleMode.FILL -> MpvScaleMode.FILL
    ScaleMode.ZOOM -> MpvScaleMode.ZOOM
}

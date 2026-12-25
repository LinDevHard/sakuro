package com.rinwave.sakuro.engine.media3

import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Rect
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceHolder
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Entering picture-in-picture rebuilds the chain twice within a few frames. Without a flush
 * Media3 blocks its playback thread on the second change, and playback never recovers. The
 * clip loops, so some rebuilds also meet a stream that Media3 has registered in advance.
 */
@UnstableApi
class UpscaleRebuildTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun rapidChainRebuildsKeepPlaying() {
        // Frames have to be consumed, as they are on screen: an unread surface stalls the chain.
        val display = HandlerThread("display").apply { start() }
        val screen = ImageReader.newInstance(FULL.width(), FULL.height(), PixelFormat.RGBA_8888, 3)
        screen.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(display.looper))
        val window = ResizableHolder(screen.surface)
        val profile = checkNotNull(BuiltInPresets.byId("anime-hd"))
        lateinit var engine: Media3PlayerEngine
        instrumentation.runOnMainSync {
            engine = Media3PlayerEngine(instrumentation.targetContext)
            engine.player.repeatMode = Player.REPEAT_MODE_ONE
            engine.attachSurface(window)
            engine.setUpscaleDisplayLimit(true)
            engine.applyUpscale(profile)
            engine.load(MediaSource("asset:///rebuild720.mp4", "rebuild"))
            engine.play()
        }
        try {
            awaitPlaying(engine, "start")
            repeat(ROUNDS) { round ->
                SystemClock.sleep(PLAY_MS)
                repeat(CHANGES) { change ->
                    instrumentation.runOnMainSync {
                        engine.applyUpscale(profile)
                        // The window shrinks into PiP, or grows back, while the chain is rebuilt.
                        if (change == 0) window.resize(if (round % 2 == 0) PIP else FULL)
                    }
                    SystemClock.sleep(CHANGE_INTERVALS_MS[round % CHANGE_INTERVALS_MS.size])
                }
                awaitPlaying(engine, "round $round")
            }
        } finally {
            instrumentation.runOnMainSync { engine.release() }
            screen.close()
            display.quitSafely()
        }
    }

    /** READY alone can be a stale answer: the position has to move too. */
    private fun awaitPlaying(engine: Media3PlayerEngine, label: String) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var moves = 0
        var last = -1L
        while (moves < REQUIRED_MOVES && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(50)
            instrumentation.runOnMainSync {
                val position = engine.player.currentPosition
                if (engine.player.isPlaying && position != last) moves++ else moves = 0
                last = position
            }
        }
        assertTrue(moves >= REQUIRED_MOVES, "$label: playback did not resume")
    }

    /** A window surface without a window: only what ExoPlayer asks a holder for. */
    private class ResizableHolder(private val surface: Surface) : SurfaceHolder {
        private val callbacks = mutableListOf<SurfaceHolder.Callback>()
        private var frame = FULL

        fun resize(size: Rect) {
            frame = size
            callbacks.toList().forEach { it.surfaceChanged(this, PixelFormat.RGBA_8888, size.width(), size.height()) }
        }

        override fun addCallback(callback: SurfaceHolder.Callback) {
            callbacks += callback
        }

        override fun removeCallback(callback: SurfaceHolder.Callback) {
            callbacks -= callback
        }

        override fun getSurface() = surface
        override fun getSurfaceFrame() = frame
        override fun isCreating() = false

        @Deprecated("Deprecated in Java")
        override fun setType(type: Int) = Unit
        override fun setFixedSize(width: Int, height: Int) = Unit
        override fun setSizeFromLayout() = Unit
        override fun setFormat(format: Int) = Unit
        override fun setKeepScreenOn(screenOn: Boolean) = Unit
        override fun lockCanvas(): Canvas? = null
        override fun lockCanvas(dirty: Rect?): Canvas? = null
        override fun unlockCanvasAndPost(canvas: Canvas?) = Unit
    }

    private companion object {
        val FULL = Rect(0, 0, 1008, 567)
        val PIP = Rect(0, 0, 562, 316)
        const val ROUNDS = 9
        const val PLAY_MS = 700L
        const val CHANGES = 3
        val CHANGE_INTERVALS_MS = listOf(60L, 10L, 150L)
        const val REQUIRED_MOVES = 5
        const val TIMEOUT_MS = 5_000L
    }
}

package com.rinwave.sakuro.engine.media3

import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The window changes its size on rotation and in picture-in-picture, playing or paused. */
@UnstableApi
class SurfaceResizeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun aPlainVideoFollowsTheWindow() = followsTheWindow(BuiltInPresets.OFF)

    @Test
    fun anUpscaledVideoFollowsTheWindow() = followsTheWindow(BuiltInPresets.ANIME_HD)

    private fun followsTheWindow(profile: UpscaleProfile) {
        val display = HandlerThread("display").apply { start() }
        val frames = AtomicInteger()
        val screen = ImageReader.newInstance(FULL.width(), FULL.height(), PixelFormat.RGBA_8888, 3)
        screen.setOnImageAvailableListener({
            it.acquireLatestImage()?.close()
            frames.incrementAndGet()
        }, Handler(display.looper))
        val window = ResizableHolder(screen.surface)
        val states = mutableListOf<Int>()
        lateinit var engine: Media3PlayerEngine
        instrumentation.runOnMainSync {
            engine = Media3PlayerEngine(instrumentation.targetContext)
            engine.player.repeatMode = Player.REPEAT_MODE_ONE
            engine.attachSurface(window)
            engine.applyUpscale(profile)
            engine.load(MediaSource("asset:///rebuild720.mp4", "resize"))
            engine.play()
        }
        try {
            await("the video plays") { frames.get() > 10 }
            instrumentation.runOnMainSync {
                engine.player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        states += playbackState
                    }
                })
                window.resize(PIP)
            }
            val resizedAt = frames.get()
            await("frames keep coming") { frames.get() > resizedAt + 10 }
            instrumentation.runOnMainSync {
                assertEquals(emptyList(), states, "a playing video is interrupted")
                engine.pause()
            }

            SystemClock.sleep(SETTLE_MS)
            val still = frames.get()
            SystemClock.sleep(SETTLE_MS)
            assertEquals(still, frames.get(), "a paused video stands still")
            instrumentation.runOnMainSync { window.resize(FULL) }
            await("the paused frame is drawn again") { frames.get() > still }

            instrumentation.runOnMainSync {
                engine.player.repeatMode = Player.REPEAT_MODE_OFF
                engine.play()
            }
            await("the video ends") { engine.state.value.status == PlaybackStatus.ENDED }
            SystemClock.sleep(SETTLE_MS)
            val ended = frames.get()
            instrumentation.runOnMainSync { window.resize(PIP) }
            await("the last frame is drawn again") { frames.get() > ended }
            await("the video stays ended") { engine.state.value.status == PlaybackStatus.ENDED }
        } finally {
            instrumentation.runOnMainSync { engine.release() }
            screen.close()
            display.quitSafely()
        }
    }

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (!condition() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(20)
        assertTrue(condition(), what)
    }

    private companion object {
        const val SETTLE_MS = 700L
        const val TIMEOUT_MS = 8_000L
    }
}

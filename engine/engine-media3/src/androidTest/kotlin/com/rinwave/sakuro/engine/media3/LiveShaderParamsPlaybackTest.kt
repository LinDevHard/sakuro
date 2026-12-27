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
import com.rinwave.sakuro.core.player.UpscaleRuntimeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Dragging a `DYNAMIC` shader param must not stop, buffer or re-prepare the video. */
@UnstableApi
class LiveShaderParamsPlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun casSharpnessChangesWhilePlaying() = dragWhilePlaying("CAS.glsl", "SHARPENING")

    @Test
    fun denoiseIntensityChangesWhilePlaying() = dragWhilePlaying("Sakuro_Denoise_Bilateral.glsl", "intensity")

    private fun dragWhilePlaying(file: String, param: String) {
        val display = HandlerThread("display").apply { start() }
        val screen = ImageReader.newInstance(1280, 720, PixelFormat.RGBA_8888, 3)
        val pixels = AtomicLong()
        screen.setOnImageAvailableListener({ reader ->
            reader.acquireLatestImage()?.use { image ->
                pixels.set(CRC32().apply { update(image.planes[0].buffer) }.value)
            }
        }, Handler(display.looper))
        fun profile(value: Float) = UpscaleProfile(
            "live", "live", shaderChain = listOf(file), shaderParams = mapOf(file to mapOf(param to value)),
        )
        val states = mutableListOf<Int>()
        lateinit var engine: Media3PlayerEngine
        instrumentation.runOnMainSync {
            engine = Media3PlayerEngine(instrumentation.targetContext)
            engine.player.repeatMode = Player.REPEAT_MODE_ONE
            engine.attachSurface(ResizableHolder(screen.surface))
            engine.setUpscaleDisplayLimit(true)
            engine.applyUpscale(profile(0f))
            engine.load(MediaSource("asset:///rebuild720.mp4", "live"))
            engine.play()
        }
        try {
            await("playing") { engine.player.isPlaying && engine.player.videoFormat != null }
            // The first known video size rebuilds the chain once; let that pass.
            SystemClock.sleep(1_500)
            await("playing after sizing") { engine.player.isPlaying }
            instrumentation.runOnMainSync {
                val stats = runBlocking { engine.debugStats.first() }
                assertEquals(UpscaleRuntimeState.APPLIED, stats.upscaleRuntimeState)
                engine.player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) { states += playbackState }
                })
            }
            for (step in 1..40) {
                instrumentation.runOnMainSync { engine.applyUpscale(profile(step / 40f)) }
                SystemClock.sleep(16)
            }
            instrumentation.runOnMainSync {
                assertTrue(engine.player.isPlaying)
                assertEquals(emptyList(), states, "the player left READY")
                engine.pause()
                // Inside a frame, so that the 1 ms redraw seeks stay on it.
                engine.seekTo(STILL_MS)
            }
            // The still frame follows the value there and back, so the difference is the shader's.
            SystemClock.sleep(SETTLE_MS)
            val strong = pixels.get()
            instrumentation.runOnMainSync { engine.applyUpscale(profile(0f)) }
            SystemClock.sleep(SETTLE_MS)
            assertNotEquals(strong, pixels.get(), "the picture did not follow $param")
            instrumentation.runOnMainSync { engine.applyUpscale(profile(1f)) }
            SystemClock.sleep(SETTLE_MS)
            assertEquals(strong, pixels.get(), "the picture did not come back")
        } finally {
            instrumentation.runOnMainSync { engine.release() }
            display.quitSafely()
            display.join()
            screen.close()
        }
    }

    private fun await(label: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 8_000
        var met = false
        while (!met && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(50)
            instrumentation.runOnMainSync { met = condition() }
        }
        assertTrue(met, label)
    }

    private companion object {
        const val SETTLE_MS = 1_000L
        const val STILL_MS = 510L
    }
}

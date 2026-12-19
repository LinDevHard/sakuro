package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.graphics.PixelFormat
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.rinwave.media3.usershader.MpvUserShaderParser
import com.rinwave.media3.usershader.UserShaderGlEffect
import com.rinwave.sakuro.core.player.UpscaleRuntimeState
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertTrue

@UnstableApi
class HevcPlaybackTest {
    @Test fun switchAfterSustainedDrops() = play("switch10.mp4")

    @Test fun main() = play("yuv420p.mp4")

    @Test fun main10() = play("yuv420p10le.mp4")

    @Test fun fullRangeBt709() = play("full709.mp4")

    @Test fun matroska() = play("main10.mkv")

    @Test fun seekAfterDrain() = play("main10.mkv", replay = true)

    @Test fun shaderOnMain10() = play("main10.mkv", shader = true)

    @Test fun switchToAnime4k() = play("main10.mkv", anime = true)

    private fun play(format: String, replay: Boolean = false, shader: Boolean = false, anime: Boolean = false) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.context
        val done = CountDownLatch(1)
        val sharedBefore = HevcNative.sharedFrames()
        val frames = AtomicInteger()
        val magenta = AtomicInteger()
        val colors = AtomicInteger()
        val chain = if (anime) UpscaleEffectChain.build(context, BuiltInPresets.ANIME_HD, 64) else null
        var seek = replay
        var failure: PlaybackException? = null
        lateinit var player: ExoPlayer
        ImageReader.newInstance(96, 64, PixelFormat.RGBA_8888, 3).use { reader ->
            reader.setOnImageAvailableListener({
                it.acquireNextImage()?.use { image ->
                    if (frames.incrementAndGet() == 3 && chain != null) {
                        val compare = UpscaleCompare()
                        player.setVideoEffects(listOf(compare.captureEffect) + chain.effects + compare.mergeEffect)
                    }
                    if (image.matchesReference(format)) colors.incrementAndGet()
                    if (shader && image.hasSplit()) magenta.incrementAndGet()
                }
            }, Handler(Looper.getMainLooper()))
            instrumentation.runOnMainSync {
                player = ExoPlayer.Builder(context, factory(context, format)).build()
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState != Player.STATE_ENDED) return
                        if (seek) {
                            seek = false
                            player.seekTo(300)
                        } else {
                            done.countDown()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        failure = error
                        done.countDown()
                    }
                })
                if (shader) {
                    val compare = UpscaleCompare().apply { split = 0.5f }
                    player.setVideoEffects(listOf(compare.captureEffect, magentaEffect(), compare.mergeEffect))
                }
                player.setVideoSurface(reader.surface)
                player.setMediaItem(MediaItem.fromUri("asset:///$format"))
                player.prepare()
                player.play()
            }
            try {
                assertTrue(done.await(15, TimeUnit.SECONDS), "Playback stalled")
                failure?.let { throw it }
                verifyOutput(shader, magenta.get(), chain?.telemetry, colors.get())
                verifyFrameCount(format, replay, frames.get(), HevcNative.sharedFrames() - sharedBefore)
            } finally {
                instrumentation.runOnMainSync { player.release() }
            }
        }
    }

    private fun factory(context: Context, format: String): RenderersFactory {
        if (format == "switch10.mp4") {
            return RenderersFactory { handler, listener, _, _, _ ->
                arrayOf(object : HevcRenderer(context, 0, handler, listener) {
                    private var sample = 0

                    override fun renderOutputBuffer(
                        outputBuffer: VideoDecoderOutputBuffer,
                        presentationTimeUs: Long,
                        outputFormat: Format,
                    ) {
                        sample++
                        if (sample <= 48 && sample % 2 == 0) {
                            dropOutputBuffer(outputBuffer)
                        } else {
                            super.renderOutputBuffer(outputBuffer, presentationTimeUs, outputFormat)
                        }
                    }
                })
            }
        }
        val fallback = HevcFallback()
        fallback.retry("MediaCodecVideoRenderer", PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, true)
        return SyncRenderersFactory(context, { it }, { 0L }).setMediaCodecSelector(fallback.selector)
    }

    private fun verifyFrameCount(format: String, replay: Boolean, count: Int, shared: Int) {
        if (format == "switch10.mp4") {
            assertTrue(count >= 36, "Only $count frames across the output switch")
            assertTrue(shared <= 24, "Vulkan continued after sustained drops")
            if (requireShared()) assertTrue(shared > 0, "Expected initial Vulkan frames")
            return
        }
        val minimum = if (replay) 14 else 8
        assertTrue(count >= minimum, "Only $count frames displayed")
        if (requireShared()) {
            assertTrue(shared >= count, "Vulkan submitted $shared shared frames for $count displayed frames")
        }
    }

    private fun requireShared() = InstrumentationRegistry.getArguments().getString("requireShared") == "true"

    private fun verifyOutput(shader: Boolean, shaded: Int, telemetry: EffectChainTelemetry?, colors: Int) {
        when {
            shader -> assertTrue(shaded >= 5, "Only $shaded shaded frames")
            telemetry != null -> {
                val stats = telemetry.snapshot(96, 64)
                assertTrue(stats.runtimeState == UpscaleRuntimeState.APPLIED, stats.toString())
            }
            else -> assertTrue(colors >= 3, "Only $colors frames matched the reference colors")
        }
    }

    private fun Image.matchesReference(format: String): Boolean {
        if (format != "full709.mp4") return matchesColorBars()
        // 10-bit full-range BT.709, Y=512, U=400, V=640. Allow rounding in the SDR pipeline.
        val plane = planes.first().buffer
        return listOf(178, 118, 76).withIndex().all { (index, expected) ->
            kotlin.math.abs((plane.get(index).toInt() and 255) - expected) <= 6
        }
    }

    // Bottom row of the FFmpeg testsrc2 fixture. A vertical flip puts dark bars here.
    private fun Image.matchesColorBars(): Boolean {
        val plane = planes.first()
        fun matches(x: Int, channel: Int): Boolean {
            val offset = plane.rowStride * 58 + plane.pixelStride * x
            return (0..2).all {
                val value = plane.buffer.get(offset + it).toInt() and 255
                if (it == channel) value >= 225 else value <= 30
            }
        }
        return matches(8, 0) && matches(24, 1) && matches(56, 2)
    }

    private fun Image.hasSplit() = !isMagenta(32) && isMagenta(72)

    private fun Image.isMagenta(x: Int): Boolean {
        val plane = planes.first()
        val offset = plane.rowStride * 8 + plane.pixelStride * x
        val pixels = plane.buffer
        return pixels.get(offset) < 0 && pixels.get(offset + 1).toInt() in 0..30 && pixels.get(offset + 2) < 0
    }

    private fun magentaEffect() = UserShaderGlEffect(
        MpvUserShaderParser.parse(
            """
            //!DESC FFmpeg output probe
            //!HOOK MAIN
            //!BIND HOOKED
            vec4 hook() { return vec4(1.0, 0.0, 1.0, 1.0); }
            """.trimIndent(),
        ),
    )
}

package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.view.Surface
import androidx.media3.common.ColorInfo
import androidx.media3.common.DebugViewProvider
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.SurfaceInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.VideoFrameProcessor
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.effect.DefaultVideoFrameProcessor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Keep the display Surface owned by GL even when effects are toggled off during playback. */
@UnstableApi
internal class HevcFrames(private val context: Context) {
    var effects: List<Effect> = emptyList()
    var size: Size = Size.UNKNOWN
    private var output: SurfaceInfo? = null
    private var processor: VideoFrameProcessor? = null
    private var input: Size? = null
    private var active: List<Effect>? = null

    @Volatile private var failure: VideoFrameProcessingException? = null

    @Volatile private var ready = CountDownLatch(1)

    private val listener = object : VideoFrameProcessor.Listener {
        override fun onInputStreamRegistered(inputType: Int, format: Format, effects: List<Effect>) {
            ready.countDown()
        }

        override fun onError(exception: VideoFrameProcessingException) {
            failure = exception
            ready.countDown()
        }
    }

    private fun create(): VideoFrameProcessor = DefaultVideoFrameProcessor.Factory.Builder().build().create(
        context, DebugViewProvider.NONE, ColorInfo.SDR_BT709_LIMITED, true, Runnable::run, listener,
    )

    fun draw(frame: VideoDecoderOutputBuffer, surface: Surface) {
        try {
            val pipeline = processor ?: create().also { processor = it }
            val source = Size(frame.width, frame.height)
            val target = size.takeIf { it.width > 0 && it.height > 0 } ?: source
            val next = SurfaceInfo(surface, target.width, target.height)
            if (output != next) {
                pipeline.setOutputSurfaceInfo(next)
                output = next
            }
            if (input != source || active != effects) configure(pipeline, source)
            checkPipeline()
            if (!pipeline.registerInputFrame() || !HevcNative.draw(frame.decoderPrivate, pipeline.inputSurface)) {
                throw DecoderException("HEVC frame submission failed")
            }
        } catch (error: VideoFrameProcessingException) {
            throw DecoderException(error)
        }
    }

    private fun checkPipeline() {
        failure?.let { throw DecoderException(it) }
    }

    private fun configure(pipeline: VideoFrameProcessor, source: Size) {
        val format = Format.Builder().setWidth(source.width).setHeight(source.height)
            .setColorInfo(ColorInfo.SDR_BT709_LIMITED).build()
        ready = CountDownLatch(1)
        pipeline.registerInputStream(VideoFrameProcessor.INPUT_TYPE_SURFACE, format, effects, 0L)
        if (!ready.await(2, TimeUnit.SECONDS)) throw DecoderException("HEVC effects configuration timed out")
        input = source
        active = effects
    }

    fun detach() {
        processor?.setOutputSurfaceInfo(null)
        output = null
    }

    fun flush() {
        processor?.flush()
    }

    fun release() {
        processor?.release()
        processor = null
        input = null
        active = null
        output = null
        failure = null
    }
}

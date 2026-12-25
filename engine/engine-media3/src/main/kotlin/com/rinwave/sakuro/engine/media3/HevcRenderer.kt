package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.os.Handler
import android.view.Surface
import androidx.annotation.Keep
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.decoder.Decoder
import androidx.media3.decoder.DecoderException
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.decoder.VideoDecoderOutputBuffer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.DecoderVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import java.nio.ByteBuffer

internal fun canDecodeHevc(mime: String?, encrypted: Boolean, hdr: Boolean) =
    mime == MimeTypes.VIDEO_H265 && !encrypted && !hdr

internal fun hevcHeaders(parts: List<ByteArray>): ByteArray =
    parts.fold(byteArrayOf()) { bytes, part -> bytes + part }

internal const val HEVC_DECODER = "FFmpeg HEVC (software)"

@UnstableApi
internal fun Format.canUseHevcFallback() = canDecodeHevc(
    sampleMimeType,
    drmInitData != null || cryptoType != C.CRYPTO_TYPE_NONE,
    ColorInfo.isTransferHdr(colorInfo),
) && (width <= 0 || height <= 0 || width.toLong() * height <= 4096 * 2304)

@UnstableApi
internal class HevcFallback {
    @Volatile private var forced = false

    val selector = MediaCodecSelector { mime, secure, tunneling ->
        val clearVideo = !secure && !tunneling
        if (forced && mime == MimeTypes.VIDEO_H265 && clearVideo) {
            emptyList()
        } else {
            MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
        }
    }

    fun reset() {
        forced = false
    }

    fun retry(renderer: String?, code: Int, eligible: Boolean): Boolean {
        val decoderFailed = code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            code == PlaybackException.ERROR_CODE_DECODING_FAILED
        val hardwareError = renderer == "MediaCodecVideoRenderer" && decoderFailed
        if (forced || !eligible || !hardwareError) return false
        forced = true
        return true
    }
}

@UnstableApi
internal open class HevcRenderer(
    context: Context,
    joinMs: Long,
    handler: Handler,
    listener: VideoRendererEventListener,
) :
    DecoderVideoRenderer(joinMs, handler, listener, 50) {
    private val frames = HevcFrames(context.applicationContext)
    private var policy = HevcOutputPolicy()

    override fun getName() = "SakuroHevcRenderer"

    override fun handleMessage(messageType: Int, message: Any?) {
        when (messageType) {
            Renderer.MSG_SET_VIDEO_EFFECTS -> frames.effects = (message as List<*>).map { it as Effect }
            Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION -> frames.size = message as Size
            Renderer.MSG_SET_VIDEO_OUTPUT -> frames.detach()
        }
        super.handleMessage(messageType, message)
    }

    override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) {
        super.onPositionReset(positionUs, joining, sampleStreamIsResetToKeyFrame)
        policy.resetWindow()
        frames.flush()
    }

    override fun onDisabled() {
        try {
            // Disconnect the EGL producer before Media3 releases its input Surface.
            super.onDisabled()
        } finally {
            frames.release()
        }
    }

    override fun supportsFormat(format: Format): Int {
        val supported = format.canUseHevcFallback()
        return RendererCapabilities.create(if (supported) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE)
    }

    override fun createDecoder(format: Format, cryptoConfig: CryptoConfig?): HevcDecoder {
        policy = HevcOutputPolicy()
        return HevcDecoder(hevcHeaders(format.initializationData))
    }

    private fun updateOutput(buffer: VideoDecoderOutputBuffer, dropped: Boolean) {
        if (policy.record(dropped) && HevcNative.preferGles(buffer.decoderPrivate)) {
            // A new producer needs a fresh SurfaceTexture and timestamp sequence.
            frames.release()
        }
    }

    override fun dropOutputBuffer(outputBuffer: VideoDecoderOutputBuffer) {
        updateOutput(outputBuffer, dropped = true)
        super.dropOutputBuffer(outputBuffer)
    }

    override fun setDecoderOutputMode(outputMode: Int) = Unit

    override fun renderOutputBufferToSurface(outputBuffer: VideoDecoderOutputBuffer, surface: Surface) {
        try {
            updateOutput(outputBuffer, dropped = false)
            frames.draw(outputBuffer, surface)
        } finally {
            outputBuffer.release()
        }
    }
}

// DecoderVideoRenderer holds one output at a time. Keep its AVFrame alive until release.
// FFmpeg can return EAGAIN even for the drain packet. Retry it after consuming output.
@UnstableApi
internal class HevcDecoder(headers: ByteArray) :
    Decoder<DecoderInputBuffer, VideoDecoderOutputBuffer, DecoderException> {
    private val input = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)
    private val info = LongArray(3)
    private var held = false
    private val output = VideoDecoderOutputBuffer { held = false }
    private var pending = false
    private var startUs = Long.MIN_VALUE
    private var handle = HevcNative.open(headers).also {
        if (it == 0L) throw DecoderException("HEVC initialization failed")
    }

    override fun getName() = HEVC_DECODER

    override fun setOutputStartTimeUs(outputStartTimeUs: Long) {
        startUs = outputStartTimeUs
    }

    override fun dequeueInputBuffer(): DecoderInputBuffer? =
        if (pending) null else input.apply { clear() }

    override fun queueInputBuffer(inputBuffer: DecoderInputBuffer) {
        val data = if (inputBuffer.isEndOfStream) null else requireNotNull(inputBuffer.data)
        val result = HevcNative.send(handle, data, data?.remaining() ?: 0, inputBuffer.timeUs)
        if (result < 0) throw DecoderException("HEVC packet error $result")
        pending = result == 0
    }

    override fun dequeueOutputBuffer(): VideoDecoderOutputBuffer? {
        if (held) return null
        output.clear()
        output.skippedOutputBufferCount = 0
        while (true) {
            val result = HevcNative.receive(handle, info)
            if (pending) queueInputBuffer(input)
            when (result) {
                0 -> return null
                1 -> {
                    if (info[0] < startUs) {
                        output.skippedOutputBufferCount++
                        continue
                    }
                    output.init(info[0], C.VIDEO_OUTPUT_MODE_SURFACE_YUV, null)
                    output.initForPrivateFrame(info[1].toInt(), info[2].toInt())
                    output.decoderPrivate = handle
                }
                2 -> output.setFlags(C.BUFFER_FLAG_END_OF_STREAM)
                else -> throw DecoderException("HEVC decode error $result")
            }
            held = true
            return output
        }
    }

    override fun flush() {
        pending = false
        held = false
        HevcNative.flush(handle)
    }

    override fun release() {
        if (handle != 0L) HevcNative.close(handle)
        handle = 0
    }
}

@Keep
internal object HevcNative {
    init { System.loadLibrary("sakuro_ffmpeg") }
    external fun sharedFrames(): Int
    external fun open(headers: ByteArray): Long
    external fun send(handle: Long, data: ByteBuffer?, size: Int, pts: Long): Int
    external fun receive(handle: Long, info: LongArray): Int
    external fun draw(handle: Long, surface: Surface): Boolean
    external fun preferGles(handle: Long): Boolean
    external fun flush(handle: Long)
    external fun close(handle: Long)
}

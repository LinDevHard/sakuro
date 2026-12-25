package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.NoSampleRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import io.github.peerless2012.ass.media.AssHandler

/**
 * The user's sync offsets: the text renderer gets its own clock ([subtitlePositionUs]) and the
 * audio sink shifts the playback clock ([audioDelayUs], see [AudioDelaySink]).
 *
 * FFmpeg decodes audio the platform cannot (DTS, TrueHD …), or everything it is built for when
 * [preferSoftwareAudio] is on. The latter also bypasses passthrough to a receiver.
 */
@UnstableApi
internal class SyncRenderersFactory(
    context: Context,
    private val subtitlePositionUs: (Long) -> Long,
    private val audioDelayUs: () -> Long,
    private val assHandler: AssHandler? = null,
    private val preferSoftwareAudio: Boolean = false,
) : DefaultRenderersFactory(context) {
    override fun buildMiscellaneousRenderers(
        context: Context,
        eventHandler: Handler,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        super.buildMiscellaneousRenderers(context, eventHandler, extensionRendererMode, out)
        // Replace libass's unadjusted AssRenderer for OVERLAY_OPEN_GL only.
        assHandler?.let { out += AssOverlayClock(it, subtitlePositionUs) }
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        super.buildVideoRenderers(
            context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
            eventHandler, eventListener, allowedVideoJoiningTimeMs, out,
        )
        // Media3 maps equal-capability tracks to the first renderer. Keep MediaCodec first.
        out += HevcRenderer(context, allowedVideoJoiningTimeMs, eventHandler, eventListener)
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>,
    ) {
        val first = out.size
        super.buildAudioRenderers(
            context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
            audioSink, eventHandler, eventListener, out,
        )
        // Media3 maps equal-capability tracks to the first renderer.
        val index = if (preferSoftwareAudio) first else out.size
        out.add(index, FfmpegAudioRenderer(eventHandler, eventListener, audioSink))
    }

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink? = super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
        ?.let { AudioDelaySink(it, audioDelayUs) }

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val renderers = arrayListOf<Renderer>()
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, renderers)
        renderers.forEach { renderer ->
            out += if (renderer is TextRenderer) SubtitleDelayRenderer(renderer, subtitlePositionUs) else renderer
        }
    }
}

@UnstableApi
private class AssOverlayClock(
    private val handler: AssHandler,
    private val subtitlePositionUs: (Long) -> Long,
) : NoSampleRenderer() {
    private var streamOffsetUs = 0L
    private var redraw = true

    override fun getName() = "AssOverlayClock"

    override fun onRendererOffsetChanged(offsetUs: Long) {
        streamOffsetUs = offsetUs
    }

    override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) {
        redraw = true
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val timeUs = subtitlePositionUs(positionUs - streamOffsetUs)
        handler.videoTime = timeUs
        // AssHandler throttles callbacks. A paused seek may have no subsequent frame.
        if (redraw) {
            redraw = false
            handler.videoTimeCallback?.invoke(timeUs)
        }
    }
}

@UnstableApi
private class SubtitleDelayRenderer(
    private val text: TextRenderer,
    private val subtitlePositionUs: (Long) -> Long,
) : Renderer by text {
    private var nativeOffset = false

    private fun adjusted(positionUs: Long) = if (nativeOffset) positionUs else subtitlePositionUs(positionUs)

    private var timeline: Timeline = Timeline.EMPTY
    private var periodId: MediaSource.MediaPeriodId? = null
    private var streamOffsetUs = 0L

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        text.render(adjusted(positionUs), elapsedRealtimeUs)
    }

    override fun resetPosition(positionUs: Long, sampleStreamIsResetToKeyFrame: Boolean) =
        text.resetPosition(adjusted(positionUs), sampleStreamIsResetToKeyFrame)

    override fun enable(
        configuration: RendererConfiguration,
        formats: Array<Format>,
        stream: SampleStream,
        positionUs: Long,
        joining: Boolean,
        mayRenderStartOfStream: Boolean,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        nativeOffset = usesNativeOffset(formats.firstOrNull()?.id)
        periodId = mediaPeriodId
        streamOffsetUs = offsetUs
        text.enable(
            configuration, formats, stream, adjusted(positionUs), joining,
            mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId,
        )
    }

    override fun replaceStream(
        formats: Array<Format>, stream: SampleStream, startPositionUs: Long, offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        nativeOffset = usesNativeOffset(formats.firstOrNull()?.id)
        periodId = mediaPeriodId
        streamOffsetUs = offsetUs
        text.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun setTimeline(timeline: Timeline) {
        this.timeline = timeline
        text.setTimeline(timeline)
        if (text.isCurrentStreamFinal) updateFinalStreamEnd()
    }

    override fun setCurrentStreamFinal() {
        text.setCurrentStreamFinal()
        // RendererHolder only supplies this to concrete TextRenderers. Preserve it for our wrapper.
        updateFinalStreamEnd()
    }

    private fun updateFinalStreamEnd() {
        val id = periodId ?: return
        val index = timeline.getIndexOfPeriod(id.periodUid)
        if (index == C.INDEX_UNSET) return
        val period = timeline.getPeriod(index, Timeline.Period())
        val durationUs = if (id.isAd) {
            period.getAdDurationUs(id.adGroupIndex, id.adIndexInAdGroup)
        } else {
            period.durationUs
        }
        if (durationUs != C.TIME_UNSET) {
            text.setFinalStreamEndPositionUs(adjusted(streamOffsetUs + durationUs))
        }
    }
}

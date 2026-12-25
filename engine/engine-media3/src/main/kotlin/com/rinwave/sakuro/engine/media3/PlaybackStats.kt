package com.rinwave.sakuro.engine.media3

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.rinwave.sakuro.core.model.DisplayLimitStatus
import com.rinwave.sakuro.core.player.DebugStats
import kotlinx.coroutines.flow.first

/** What the debug overlay, the diagnostic report and the adaptive loop know about playback. */
@OptIn(UnstableApi::class)
internal class PlaybackStats(
    private val player: ExoPlayer,
    private val chain: UpscaleChain,
    private val live: LiveWindow,
) : AnalyticsListener {
    private var videoDecoderName: String? = null
    private var audioDecoderName: String? = null
    private var droppedFrames = 0

    /** (rendered buffers, elapsedRealtime) of the previous stats poll, for the FPS delta. */
    private var lastRenderSample: Pair<Int, Long>? = null

    fun reset() {
        videoDecoderName = null
        droppedFrames = 0
        lastRenderSample = null
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrameCount: Int,
        elapsedMs: Long,
    ) {
        droppedFrames += droppedFrameCount
    }

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        videoDecoderName = decoderName
    }

    override fun onAudioDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        audioDecoderName = decoderName
    }

    fun snapshot(sourceWidth: Int, sourceHeight: Int): DebugStats {
        val videoFormat = player.videoFormat
        val audioFormat = player.audioFormat
        val applied = chain.telemetry.snapshot(sourceWidth, sourceHeight)
        return DebugStats(
            engine = "Media3/ExoPlayer",
            videoCodec = videoFormat?.codecs ?: videoFormat?.sampleMimeType,
            videoDecoder = videoDecoderName,
            sourceResolution = videoFormat?.let { "${it.width}x${it.height}" },
            outputResolution = applied.outputWidth?.let { width ->
                applied.outputHeight?.let { height -> "${width}x$height" }
            },
            videoFps = videoFormat?.frameRate?.takeIf { it > 0 },
            droppedFrames = droppedFrames,
            renderedFrames = player.videoDecoderCounters?.renderedOutputBufferCount,
            renderFps = sampleRenderFps(),
            bitrateKbps = videoFormat?.bitrateKbps(),
            colorInfo = videoFormat?.colorInfo?.toLogString(),
            audioCodec = audioFormat?.codecs ?: audioFormat?.sampleMimeType,
            audioChannels = audioFormat?.channelCount?.takeIf { it != Format.NO_VALUE },
            audioSampleRateHz = audioFormat?.sampleRate?.takeIf { it != Format.NO_VALUE },
            upscaleProfile = chain.profile.name,
            upscalePasses = applied.effects,
            upscaleRuntimeState = applied.runtimeState,
            upscaleRuntimeReason = applied.degradedReasons.takeIf { it.isNotEmpty() }?.joinToString("; "),
            upscaleDisplayLimit = chain.displayLimitStatus,
            extras = buildMap {
                if (player.isCurrentMediaItemLive) {
                    val latency = player.currentLiveOffset.takeIf { it != C.TIME_UNSET }
                    put(
                        "live latency",
                        listOfNotNull(
                            latency?.let { "${it}ms" },
                            live.targetOffsetMs()?.let { "target ${it}ms" },
                            "speed ${player.playbackParameters.speed}",
                        ).joinToString(" · "),
                    )
                }
                audioDecoderName?.let { put("audio decoder", it) }
                DeviceGpu.capabilities?.let { put("gpu", it.summary()) }
                chain.displayLimitStatus?.let { put("screen limit", it.technicalText()) }
                if (applied.pending) put("shader graph", "pending")
                if (applied.degradedReasons.isNotEmpty()) {
                    put("shader graph", "degraded: ${applied.degradedReasons.joinToString("; ")}")
                }
            },
        )
    }

    /**
     * Output FPS from the rendered-buffer counter between two stats polls;
     * null on the first poll and whenever the counter did not move forward
     * (paused, or the decoder was reset).
     */
    private fun sampleRenderFps(): Float? {
        val rendered = player.videoDecoderCounters?.renderedOutputBufferCount ?: return null
        val now = SystemClock.elapsedRealtime()
        val previous = lastRenderSample
        lastRenderSample = rendered to now
        if (previous == null) return null
        val frames = rendered - previous.first
        val elapsedMs = now - previous.second
        if (frames < 0 || elapsedMs <= 0) return null
        return frames * MS_IN_SECOND_F / elapsedMs
    }

    private fun DisplayLimitStatus.technicalText(): String = when (kind) {
        DisplayLimitStatus.Kind.LIMITED -> "upscale ×$requestedFactor → ×$effectiveFactor (screen ${screenHeight}p)"
        DisplayLimitStatus.Kind.SKIPPED -> "upscale skipped (screen ${screenHeight}p)"
    }

    private fun Format.bitrateKbps(): Int? {
        val bitrate = when {
            averageBitrate != Format.NO_VALUE -> averageBitrate
            peakBitrate != Format.NO_VALUE -> peakBitrate
            else -> return null
        }
        return bitrate / 1000
    }

    private companion object {
        const val MS_IN_SECOND_F = 1000f
    }
}

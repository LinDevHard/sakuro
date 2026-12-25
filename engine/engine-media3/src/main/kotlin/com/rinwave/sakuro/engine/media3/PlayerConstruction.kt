package com.rinwave.sakuro.engine.media3

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.AssHandlerConfig
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType

/** libass when the user asked for it and it ships for this device; otherwise Media3 draws ASS. */
@OptIn(UnstableApi::class)
internal fun createAssHandler(requested: Boolean): AssHandler? =
    if (requested && LibassNative.available) {
        AssHandler(AssRenderType.OVERLAY_OPEN_GL, AssHandlerConfig())
    } else {
        null
    }

// Tuning from Reddit's production ExoPlayer experiments (Alexey Bykov, "Improving video
// playback with ExoPlayer"): decoder fallback and a remembered bandwidth estimate
// ([StreamNetwork.bandwidthMeter]). Their shorter start buffer (1 s, 2 s after a stall,
// min = max 50 s) is Media3's own DefaultLoadControl default since 1.9, which also keeps
// smaller, separate buffers for local files, so no custom LoadControl is set.
@OptIn(UnstableApi::class)
@Suppress("LongParameterList")
internal fun buildPlayer(
    context: Context,
    dataSources: DataSource.Factory,
    delays: TrackDelays,
    assHandler: AssHandler?,
    hevcFallback: HevcFallback,
    preferSoftwareAudio: Boolean,
): ExoPlayer {
    val assParserFactory = assHandler?.let(::AssSubtitleParserFactory)
    return ExoPlayer.Builder(
        context,
        SyncRenderersFactory(
            context,
            subtitlePositionUs = { delays.subtitles.subtitlePositionUs(it) },
            audioDelayUs = { delays.audioUs },
            assHandler = assHandler,
            preferSoftwareAudio = preferSoftwareAudio,
        )
            // A busy or missing hardware decoder (error 4001, often held by another app) falls
            // back to the next decoder, software if need be: slower, but it plays (−0.9% errors).
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(hevcFallback.selector),
    ).setMediaSourceFactory(
        DefaultMediaSourceFactory(
            dataSources,
            if (assHandler != null && assParserFactory != null) {
                // MKV: ASS tracks and font attachments go to libass.
                DefaultExtractorsFactory().withAssMkvSupport(assParserFactory, assHandler)
            } else {
                DefaultExtractorsFactory()
            },
        )
            .setSubtitleParserFactory(assParserFactory ?: DefaultSubtitleParserFactory(SubtitleCharset::detectRange))
            .setLoadErrorHandlingPolicy(StreamLoadErrorPolicy()),
    ).setBandwidthMeter(
        StreamNetwork.get(context).bandwidthMeter,
    ).setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build(),
        true,
    ).setHandleAudioBecomingNoisy(true).build()
}

/**
 * libass ships for arm64-v8a, armeabi-v7a and x86_64 only. On any other ABI (32-bit x86) the
 * load fails and the engine keeps Media3's built-in ASS rendering instead of crashing later.
 */
private object LibassNative {
    val available: Boolean by lazy { runCatching { System.loadLibrary("asskt") }.isSuccess }
}

package com.rinwave.sakuro.engine.media3

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plays fixtures with one tone per channel through FFmpeg and checks the PCM sent to the sink. */
@UnstableApi
class SoftwareAudioTest {
    private val surround = listOf(300, 500, 700, 60, 1100, 1300)
    private val stereo = listOf(300, 500)

    @Test fun ac3() = decode("ac3.mkv", surround, seconds = 2.0)

    @Test fun eac3() = decode("eac3.mkv", surround, seconds = 2.0)

    @Test fun dts() = decode("dts.mkv", surround, seconds = 2.0)

    @Test fun trueHd() = decode("truehd.mkv", surround, seconds = 1.0)

    @Test fun mp2() = decode("mp2.mkv", stereo, seconds = 2.0)

    @Test fun alac() = decode("alac.mkv", stereo, seconds = 1.0)

    @Test fun trueHdAfterSeek() = decode("truehd.mkv", surround, seconds = 1.0, replay = true)

    @Test fun dtsAfterSeek() = decode("dts.mkv", surround, seconds = 2.0, replay = true)

    /** Front left/right/centre/back centre is remixed to Android's quad: the centre goes to both fronts. */
    @Test fun centreIsNotPlayedFromTheBack() {
        val pcm = play("ac3-4.0.mkv").single()
        assertEquals(4, pcm.format.channelCount)
        assertTrue(pcm.level(0, 700) > AUDIBLE && pcm.level(1, 700) > AUDIBLE, "Centre missing in front")
        assertTrue(pcm.level(2, 700) < SILENT, "Centre leaks into the back")
        assertTrue(pcm.level(2, 900) > AUDIBLE && pcm.level(3, 900) > AUDIBLE, "Back centre missing")
    }

    /** Broadcast recordings switch between stereo and 5.1; the output keeps its first layout. */
    @Test fun layoutChangeMidStream() {
        for ((name, channels) in listOf("ac3-switch.mkv" to 2, "ac3-switch-down.mkv" to 6)) {
            val pcm = play(name).single()
            assertEquals(channels, pcm.format.channelCount, name)
            assertEquals(2.0, pcm.seconds(), 0.15, name)
            val lastHalf = pcm.level(0, 300, from = 0.6)
            assertTrue(lastHalf > AUDIBLE, "$name is silent after the change: $lastHalf")
        }
    }

    @Test fun defaultUsesFfmpegOnlyForMissingCodecs() {
        assertTrue(decoderName("mp3.mkv", preferSoftware = false).startsWith("c2."), "MP3 left the platform")
        assertTrue(decoderName("truehd.mkv", preferSoftware = false).startsWith("ffmpeg"), "TrueHD needs FFmpeg")
    }

    @Test fun preferenceMovesPlatformCodecsToFfmpeg() {
        assertTrue(decoderName("mp3.mkv", preferSoftware = true).startsWith("ffmpeg"))
    }

    private fun decode(name: String, tones: List<Int>, seconds: Double, replay: Boolean = false) {
        val runs = play(name, replay)
        assertEquals(if (replay) 2 else 1, runs.size)
        for (pcm in runs) {
            assertEquals(tones.size, pcm.format.channelCount)
            assertEquals(SAMPLE_RATE, pcm.format.sampleRate)
            assertEquals(seconds, pcm.seconds(), 0.15, "duration")
            tones.forEachIndexed { channel, tone ->
                val level = pcm.level(channel, tone)
                assertTrue(level > AUDIBLE, "$name: $tone Hz in channel $channel is $level")
                tones.filter { it != tone }.forEach { other ->
                    val leak = pcm.level(channel, other)
                    assertTrue(leak < SILENT, "$name: $other Hz leaks into channel $channel: $leak")
                }
            }
        }
    }

    /** Plays to the end, optionally again from the start; returns the PCM of every run. */
    private fun play(name: String, replay: Boolean = false): List<Pcm> {
        val context = InstrumentationRegistry.getInstrumentation().context
        val sink = RecordingSink(DefaultAudioSink.Builder(context).build())
        run(name, replay) {
            RenderersFactory { handler, _, audioListener, _, _ ->
                arrayOf(FfmpegAudioRenderer(handler, audioListener, sink))
            }
        }
        return sink.runs()
    }

    private fun decoderName(name: String, preferSoftware: Boolean): String = run(name, replay = false) { context ->
        SyncRenderersFactory(context, { it }, { 0L }, preferSoftwareAudio = preferSoftware)
    }.also { assertTrue(it.isNotEmpty(), "No audio decoder was created for $name") }

    private fun run(
        name: String,
        replay: Boolean,
        factory: (Context) -> RenderersFactory,
    ): String {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.context
        val done = CountDownLatch(1)
        var again = replay
        var failure: PlaybackException? = null
        var decoder = ""
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(context, factory(context)).build()
            player.volume = 0f
            player.addAnalyticsListener(object : AnalyticsListener {
                override fun onAudioDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    decoder = decoderName
                }
            })
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState != Player.STATE_ENDED) return
                    if (again) {
                        again = false
                        player.seekTo(0)
                    } else {
                        done.countDown()
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    failure = error
                    done.countDown()
                }
            })
            player.setMediaItem(MediaItem.fromUri("asset:///$name"))
            player.prepare()
            player.play()
        }
        try {
            assertTrue(done.await(15, TimeUnit.SECONDS), "$name stalled")
            failure?.let { throw it }
        } finally {
            instrumentation.runOnMainSync { player.release() }
        }
        return decoder
    }

    private class Pcm(val format: Format, bytes: ByteArray) {
        private val samples = ShortArray(bytes.size / 2).also {
            ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer().get(it)
        }
        private val frames = samples.size / format.channelCount

        fun seconds() = frames.toDouble() / format.sampleRate

        /** Amplitude (0..1) of [frequency] in a 0.25 s window at [from] of the length. */
        fun level(channel: Int, frequency: Int, from: Double = 0.4): Double {
            val size = format.sampleRate / 4
            val start = (frames * from).toInt()
            val step = 2 * cos(2 * PI * frequency / format.sampleRate)
            var previous = 0.0
            var beforePrevious = 0.0
            for (i in start until start + size) {
                val value = samples[i * format.channelCount + channel] / 32768.0 + step * previous - beforePrevious
                beforePrevious = previous
                previous = value
            }
            val power = previous * previous + beforePrevious * beforePrevious - step * previous * beforePrevious
            return 2 * sqrt(power.coerceAtLeast(0.0)) / size
        }
    }

    /** Records the 16-bit PCM the wrapped sink accepts; a flush starts the next run. */
    private class RecordingSink(sink: AudioSink) : ForwardingAudioSink(sink) {
        private val recorded = mutableListOf<Pair<Format, ByteArrayOutputStream>>()
        private var format: Format? = null
        private var restart = true

        override fun configure(config: AudioSink.AudioSinkConfig) {
            assertEquals(C.ENCODING_PCM_16BIT, config.format.pcmEncoding)
            format = config.format
            super.configure(config)
        }

        override fun flush() {
            restart = true
            super.flush()
        }

        override fun handleBuffer(
            buffer: ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int,
        ): Boolean {
            val view = buffer.duplicate()
            val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            val accepted = ByteArray(buffer.position() - view.position())
            if (accepted.isNotEmpty()) {
                view.get(accepted)
                if (restart) recorded += requireNotNull(format) to ByteArrayOutputStream()
                restart = false
                recorded.last().second.write(accepted)
            }
            return handled
        }

        fun runs() = recorded.map { (format, bytes) -> Pcm(format, bytes.toByteArray()) }
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val AUDIBLE = 0.05
        const val SILENT = 0.02
    }
}

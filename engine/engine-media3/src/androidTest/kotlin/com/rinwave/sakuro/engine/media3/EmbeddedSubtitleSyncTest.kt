package com.rinwave.sakuro.engine.media3

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.SubtitlePreferences
import io.github.peerless2012.ass.AssTexType
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Both MKVs contain cues at 1500–2100 and 3200–3800 ms in a five-second, 640x360 video. */
@UnstableApi
class EmbeddedSubtitleSyncTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var engine: Media3PlayerEngine
    private val overlayTimeUs = AtomicLong(C.TIME_UNSET)

    @Test fun pausedAss() = withVideo("ass") { verifyPaused(overlay = true) }

    @Test fun pausedSubRip() = withVideo("srt") { verifyPaused(overlay = false) }

    @Test fun playingAss() = withVideo("ass") { verifyPlaying(overlay = true) }

    @Test fun playingSubRip() = withVideo("srt") { verifyPlaying(overlay = false) }

    private fun verifyPlaying(overlay: Boolean) {
        main {
            engine.setSubtitlePreferences(SubtitlePreferences(delayMs = 500))
            engine.player.seekTo(0)
            engine.play()
        }
        await("first cue must be delayed") { position() in 1550..1850 && !visible(overlay) }
        await("first cue at +500 ms") { position() in 2050..2350 && visible(overlay) }
        main { engine.setSubtitlePreferences(SubtitlePreferences(delayMs = -500)) }
        await("second cue at -500 ms") { position() in 2770..3110 && visible(overlay) }
        await("second cue ends early") { position() in 3400..3700 && !visible(overlay) }
    }

    private fun verifyPaused(overlay: Boolean) {
        main { engine.player.seekTo(1800) }
        await("initial cue") { position() == 1800L && visible(overlay) }
        var interrupted = false
        main {
            engine.player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState != Player.STATE_READY) interrupted = true
                }
            })
        }
        for (delay in listOf(500L, 200L, -500L, -200L, 0L)) {
            main { engine.setSubtitlePreferences(SubtitlePreferences(delayMs = delay)) }
            await("paused delay $delay ms") {
                val correctTime = !overlay || overlayTimeUs.get() == (1800 - delay) * 1000
                correctTime && position() == 1800L && !engine.player.playWhenReady &&
                    visible(overlay) == (delay in -300L..300L)
            }
        }
        if (overlay) main { assertTrue(!interrupted, "overlay adjustment reloaded the video") }
    }

    private fun position() = engine.player.currentPosition

    private fun visible(overlay: Boolean): Boolean {
        if (!overlay) return engine.player.currentCues.cues.isNotEmpty()
        val handler = checkNotNull(engine.assHandler)
        val renderer = checkNotNull(handler.render)
        renderer.setFrameSize(640, 360)
        val timeUs = overlayTimeUs.get()
        if (timeUs == C.TIME_UNSET) return false
        return renderer.renderFrame(timeUs / 1000, AssTexType.BITMAP_ALPHA, handler.videoColorSpace) != null
    }

    private fun withVideo(type: String, test: () -> Unit) {
        main {
            engine = Media3PlayerEngine(instrumentation.targetContext, assSubtitles = true)
            checkNotNull(engine.assHandler).videoTimeCallback = overlayTimeUs::set
            engine.load(MediaSource("asset:///embedded-$type.mkv", type))
            engine.pause()
        }
        try {
            await("selected $type") {
                engine.player.currentTracks.isTypeSelected(C.TRACK_TYPE_TEXT) &&
                    (type != "ass" || engine.assHandler?.track != null)
            }
            test()
        } finally {
            main { engine.release() }
        }
    }

    private fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)

    private fun await(label: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 8000
        var ready = false
        while (!ready && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(20)
            main {
                assertEquals(null, engine.player.playerError)
                ready = engine.player.playbackState == Player.STATE_READY && condition()
            }
        }
        assertTrue(ready, "$label, overlay time = ${overlayTimeUs.get()} us")
    }
}

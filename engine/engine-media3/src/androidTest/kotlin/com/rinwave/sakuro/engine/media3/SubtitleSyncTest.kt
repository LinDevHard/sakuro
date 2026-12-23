package com.rinwave.sakuro.engine.media3

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.player.ExternalSubtitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@UnstableApi
class SubtitleSyncTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun offsetsRefreshPausedCueWithoutRestartingVideo() {
        val context = instrumentation.targetContext
        val file = context.cacheDir.resolve("sync-test.srt")
        val text = "Привет, мир! Проверяем синхронизацию русских субтитров."
        file.writeText("1\n00:00:01,200 --> 00:00:01,800\n$text\n", charset("windows-1251"))
        lateinit var engine: Media3PlayerEngine
        var restarts = 0
        instrumentation.runOnMainSync {
            engine = Media3PlayerEngine(context)
            engine.load(MediaSource("asset:///switch10.mp4", "sync"))
            engine.pause()
            engine.addExternalSubtitle(ExternalSubtitle(Uri.fromFile(file).toString(), file.name))
            engine.player.seekTo(1500L)
        }
        try {
            await("initial cue") { engine.player.currentCues.cues.singleOrNull()?.text.toString() == text }
            instrumentation.runOnMainSync {
                engine.player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_IDLE) restarts++
                    }
                })
            }
            // At 1500 ms a single 200 ms shift leaves the cue visible, a double shift hides it.
            for (offset in listOf(500L, 200L, -500L, -200L, 0L)) {
                instrumentation.runOnMainSync { engine.setSubtitlePreferences(SubtitlePreferences(delayMs = offset)) }
                await("offset $offset") {
                    val p = engine.player
                    val config = p.currentMediaItem?.localConfiguration?.subtitleConfigurations?.singleOrNull()
                    val visible = p.currentCues.cues.singleOrNull()?.text.toString() == text
                    config?.timeOffsetUs == offset * 1000 && p.playbackState == Player.STATE_READY &&
                        !p.playWhenReady && p.currentPosition == 1500L && visible == (offset in -300L..300L)
                }
            }
            instrumentation.runOnMainSync {
                engine.player.setPlaybackSpeed(0.5f)
                engine.play()
            }
            await("playing") { engine.player.isPlaying }
            instrumentation.runOnMainSync {
                engine.setSubtitlePreferences(SubtitlePreferences(delayMs = 1000))
            }
            await("playing cue hidden") {
                engine.player.currentPosition < 2100 && engine.player.currentCues.cues.isEmpty()
            }
            await("playing cue shifted once") {
                engine.player.currentPosition in 2180L..2500L &&
                    engine.player.currentCues.cues.singleOrNull()?.text.toString() == text
            }
            assertEquals(0, restarts)
        } finally {
            instrumentation.runOnMainSync { engine.release() }
            file.delete()
        }
    }

    private fun await(label: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 5000
        var ready = false
        while (!ready && SystemClock.elapsedRealtime() < deadline) {
            SystemClock.sleep(30)
            instrumentation.runOnMainSync { ready = condition() }
        }
        assertTrue(ready, label)
    }
}

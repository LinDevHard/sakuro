package com.rinwave.sakuro.feature.player

import androidx.compose.ui.unit.IntSize
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.lifecycle.start
import com.arkivanov.essenty.lifecycle.stop
import com.rinwave.sakuro.core.detect.ContentDetection
import com.rinwave.sakuro.core.media.PlaybackProgress
import com.rinwave.sakuro.core.media.VideoItem
import com.rinwave.sakuro.core.model.ContentClass
import com.rinwave.sakuro.core.model.DeviceStatus
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.model.SubtitlePreferences
import com.rinwave.sakuro.core.model.ThermalLevel
import com.rinwave.sakuro.core.network.NetworkEntry
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.ExternalSubtitle
import com.rinwave.sakuro.core.player.PlaybackStatus
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.player.SkipKind
import com.rinwave.sakuro.core.player.SkipSegment
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.feature.player.PlayerFixture.Companion.DURATION
import com.rinwave.sakuro.feature.player.PlayerFixture.Companion.EPISODE_1
import com.rinwave.sakuro.feature.player.PlayerFixture.Companion.EPISODE_2
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** What a playback session does, seen from outside: engine commands, outputs and stored data. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerComponentTest {

    // Lifecycle

    @Test
    fun leavingTheScreenPausesAndClosingItReleasesTheEngine() = playerTest {
        settings.setBackgroundPlayback(false)
        open()
        playing()

        assertContains(engine.during { lifecycle.pause() }, "pause")
        lifecycle.destroy()

        assertEquals(1, engine.calls.count { it == "release" })
    }

    @Test
    fun backgroundPlaybackGoesOnWithoutThePicture() = playerTest {
        settings.setBackgroundPlayback(true)
        open()
        playing()

        assertEquals(listOf("background true"), engine.during { lifecycle.stop() })
        assertEquals(listOf("background false"), engine.during { lifecycle.resume() })
    }

    @Test
    fun anEngineWithoutBackgroundPlaybackPausesOnceHidden() = playerTest {
        engineFeatures = emptySet()
        settings.setBackgroundPlayback(true)
        open()
        playing()

        assertFalse("pause" in engine.during { lifecycle.pause() })
        assertEquals(listOf("pause"), engine.during { lifecycle.stop() })
    }

    // Resume and history

    @Test
    fun anUnfinishedVideoWaitsForTheChoiceAndThenContinues() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open()

        assertEquals(120_000, player.progress.resumePosition.value)
        assertEquals("pause", engine.calls.last { it == "pause" || it == "play" })

        playing()
        val calls = engine.during { player.progress.chooseResume(continueWatching = true) }
        assertEquals(listOf("seek 120000", "play"), calls)
        assertNull(player.progress.resumePosition.value)
    }

    @Test
    fun aChoiceMadeBeforeTheVideoIsReadyIsAppliedOnceItIs() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open()

        assertEquals(emptyList(), engine.during { player.progress.chooseResume(continueWatching = true) })
        assertEquals(listOf("seek 120000", "play"), engine.during { playing() })
    }

    @Test
    fun aVideoOpenedToContinueGoesToThePositionWithoutAsking() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open(resume = true)

        assertNull(player.progress.resumePosition.value)
        // The beginning must not play before the position is reached.
        assertEquals("pause", engine.calls.last { it == "pause" || it == "play" })
        assertEquals(listOf("seek 120000", "play"), engine.during { playing() })
        assertEquals(120_000, history.entry(EPISODE_1)?.positionMs)
    }

    @Test
    fun aVideoWithoutAPositionOpenedToContinueJustPlays() = playerTest {
        open(resume = true)
        assertFalse("pause" in engine.calls)
        assertFalse(engine.during { playing() }.any { it.startsWith("seek") })
    }

    @Test
    fun startingOverForgetsThePosition() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open()
        playing()

        assertEquals(listOf("seek 0", "play"), engine.during { player.progress.chooseResume(continueWatching = false) })
        assertNull(history.entry(EPISODE_1))
    }

    @Test
    fun thePositionIsSavedWhilePlayingAndOnPause() = playerTest {
        open()
        playing(positionMs = 60_000)
        assertEquals(PlaybackProgress(60_000, DURATION), history.entry(EPISODE_1))

        playing(positionMs = 62_000)
        assertEquals(60_000, history.entry(EPISODE_1)?.positionMs)
        lifecycle.pause()
        assertEquals(62_000, history.entry(EPISODE_1)?.positionMs)
    }

    @Test
    fun anUnansweredResumeQuestionKeepsTheOldPosition() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open()
        playing(positionMs = 0)
        lifecycle.destroy()

        assertEquals(120_000, history.entry(EPISODE_1)?.positionMs)
    }

    // Queue

    @Test
    fun theEndOffersTheNextVideoAndWaitsForATap() = playerTest {
        openEpisode(autoPlayNext = false)
        playing()
        ended()

        assertEquals(EPISODE_2, player.queue.upNext.value?.video?.uri)
        assertNull(player.queue.upNext.value?.secondsLeft)
        test.advanceTimeBy(60_000)
        assertEquals(emptyList(), outputs)

        player.queue.playNext()
        assertEquals(listOf<PlayerOutput>(PlayerOutput.OpenVideo(EPISODE_2, "2.mkv")), outputs)
    }

    @Test
    fun autoplayCountsDownAndOpensTheNextVideo() = playerTest {
        openEpisode(autoPlayNext = true)
        player.queue.countdownMs = 3_000
        playing()
        ended()

        assertEquals(3, player.queue.upNext.value?.secondsLeft)
        test.advanceTimeBy(2_001)
        assertEquals(1, player.queue.upNext.value?.secondsLeft)
        assertEquals(emptyList(), outputs)
        test.advanceTimeBy(1_000)
        assertEquals(listOf<PlayerOutput>(PlayerOutput.OpenVideo(EPISODE_2, "2.mkv")), outputs)
    }

    @Test
    fun aSeriesGoesOnByItselfUntilTheUserDecides() = playerTest {
        openEpisode(autoPlayNext = null)
        assertTrue(player.queue.autoPlayNext.value)
        playing()
        ended()
        assertNotNull(player.queue.upNext.value?.secondsLeft)

        player.queue.setAutoPlayNext(false)
        assertFalse(player.queue.autoPlayNext.value)
    }

    @Test
    fun otherVideosDoNotGoOnByThemselves() = playerTest {
        fun titled(vararg titles: String) = titles.mapIndexed { index, title ->
            VideoItem("$index", title, "content://media/${index + 1}", durationMs = DURATION, folderId = "folder")
        }
        library = titled("Beach.mp4", "Forest.mp4")
        assertFalse(open().queue.autoPlayNext.value)
        lifecycle.pause()

        // The series ends here and another video follows.
        library = titled("Show - 02.mkv", "Trailer.mkv", "Show - 01.mkv")
        assertFalse(open().queue.autoPlayNext.value)
    }

    @Test
    fun aCancelledCountdownLeavesTheOffer() = playerTest {
        openEpisode(autoPlayNext = true)
        playing()
        ended()
        player.queue.cancelUpNext()
        test.advanceTimeBy(60_000)

        assertEquals(UpNext(library[1], secondsLeft = null), player.queue.upNext.value)
        assertEquals(emptyList(), outputs)
    }

    @Test
    fun seekingBackFromTheEndStopsAutoplay() = playerTest {
        openEpisode(autoPlayNext = true)
        playing()
        ended()
        playing(positionMs = 10_000)
        test.advanceTimeBy(60_000)

        assertNull(player.queue.upNext.value)
        assertEquals(emptyList(), outputs)
    }

    @Test
    fun aFinishedLiveStreamDoesNotStartTheNextVideo() = playerTest {
        openEpisode(autoPlayNext = true)
        playing()
        engine.state.update { it.copy(status = PlaybackStatus.ENDED, liveEnded = true) }
        test.advanceTimeBy(60_000)

        assertNull(player.queue.upNext.value)
        assertEquals(emptyList(), outputs)
    }

    @Test
    fun systemControlsOfferOnlyTheNeighboursThatExist() = playerTest {
        openEpisode()

        assertNull(engine.previous)
        assertNotNull(engine.next).invoke()

        assertEquals(listOf<PlayerOutput>(PlayerOutput.OpenVideo(EPISODE_2, "2.mkv")), outputs)
    }

    @Test
    fun skippingTheEndingOpensTheNextVideoOnlyWithAutoplay() = playerTest {
        openEpisode(autoPlayNext = false)
        playing(positionMs = 500_000)
        val ending = SkipSegment(SkipKind.ENDING, 500_000, DURATION)

        assertEquals(listOf("seek $DURATION"), engine.during { player.skipSegment(ending) })
        assertEquals(emptyList(), outputs)

        player.queue.setAutoPlayNext(true)
        player.skipSegment(ending)
        assertEquals(listOf<PlayerOutput>(PlayerOutput.OpenVideo(EPISODE_2, "2.mkv")), outputs)
    }

    // Upscaling

    @Test
    fun autoFollowsTheDetectedContent() = playerTest {
        open()
        player.upscale.applyPreset(UpscaleSession.AUTO_PRESET_ID)
        detection.value = ContentDetection(ContentClass.ANIME, 1f, "test")

        assertEquals(BuiltInPresets.forContentClass(ContentClass.ANIME), engine.profiles.last())
    }

    @Test
    fun contentIsNotAnalyzedForAChosenPreset() = playerTest {
        settings.setPresetId(BuiltInPresets.OFF.id)
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        assertEquals(0, classifications)

        player.upscale.applyPreset(UpscaleSession.AUTO_PRESET_ID)
        assertEquals(1, classifications)
    }

    private fun PlayerFixture.detects(content: ContentClass) {
        detectionEnds = true
        detection.value = ContentDetection(content, 1f, "test")
    }

    @Test
    fun theFirstAnimeOffersAutoOnce() = playerTest {
        detects(ContentClass.ANIME)
        open()
        assertTrue(player.upscale.offersAuto.value)
        assertEquals(BuiltInPresets.OFF, engine.profiles.last())

        player.upscale.onAutoOfferShown()
        assertTrue(player.upscale.offersAuto.value)
        assertFalse(open(EPISODE_2).upscale.offersAuto.value)
        assertEquals(1, classifications)
    }

    @Test
    fun acceptingTheOfferTurnsAutoOn() = playerTest {
        detects(ContentClass.ANIME)
        open()
        player.upscale.applyPreset(UpscaleSession.AUTO_PRESET_ID)

        assertFalse(player.upscale.offersAuto.value)
        assertEquals(UpscaleSession.AUTO_PRESET_ID, settings.presetId.value)
        assertEquals(BuiltInPresets.forContentClass(ContentClass.ANIME), engine.profiles.last())
        assertEquals(1, classifications)
    }

    @Test
    fun autoIsNotOfferedForOtherContentOrAfterAChoice() = playerTest {
        detects(ContentClass.LIVE_ACTION)
        assertFalse(open().upscale.offersAuto.value)

        detects(ContentClass.ANIME)
        settings.setPresetId(BuiltInPresets.OFF.id)
        assertFalse(open(EPISODE_2).upscale.offersAuto.value)
    }

    @Test
    fun aStreamIsNotAnalyzedForTheOffer() = playerTest {
        detects(ContentClass.ANIME)
        assertFalse(open("https://example.com/1.mkv").upscale.offersAuto.value)
        assertEquals(0, classifications)
    }

    @Test
    fun autoIsOfferedOnlyWhenTheVideoIsSmallerThanTheScreen() {
        val phone = IntSize(2400, 1080)
        val hd = PlayerState(status = PlaybackStatus.READY, videoWidth = 1280, videoHeight = 720)
        assertTrue(hd.canGrowOn(phone))
        assertFalse(hd.copy(videoWidth = 1920, videoHeight = 1080).canGrowOn(phone))
        assertFalse(hd.copy(status = PlaybackStatus.BUFFERING).canGrowOn(phone))
    }

    @Test
    fun aLiveShaderOverAutoNeedsNoAnalysis() = playerTest {
        settings.setPresetId(BuiltInPresets.OFF.id)
        open()
        player.upscale.applyShader("test.glsl")
        player.upscale.applyPreset(UpscaleSession.AUTO_PRESET_ID)
        assertEquals(1, classifications)

        player.upscale.applyShader("test.glsl")
        detection.value = ContentDetection(ContentClass.ANIME, 1f, "test")
        assertEquals(ContentDetection.UNKNOWN, player.upscale.detection.value)
    }

    @Test
    fun theDebugOverlayShowsTheContentClassOfAnyPreset() = playerTest {
        settings.setPresetId(BuiltInPresets.OFF.id)
        open()
        detection.value = ContentDetection(ContentClass.ANIME, 1f, "test")
        assertEquals(ContentDetection.UNKNOWN, player.upscale.detection.value)

        player.toggleDebugOverlay()

        assertEquals(detection.value, player.upscale.detection.value)
        assertEquals(BuiltInPresets.OFF, engine.profiles.last())
    }

    @Test
    fun aPresetIsRememberedForAllVideosAndAPinnedOneForThisFile() = playerTest {
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        assertEquals(BuiltInPresets.ANIME_HD.id, settings.presetId.value)

        player.upscale.togglePinned()
        player.upscale.applyPreset(BuiltInPresets.ANIME_SD.id)

        assertEquals(BuiltInPresets.ANIME_HD.id, settings.presetId.value)
        assertEquals(BuiltInPresets.ANIME_SD.id, pins.presetIdFor(EPISODE_1))
        assertEquals(BuiltInPresets.ANIME_SD, engine.profiles.last())
    }

    @Test
    fun aPinToADeletedPresetIsDropped() = playerTest {
        pins.pin(EPISODE_1, "deleted")
        open()

        assertEquals(settings.presetId.value, player.upscale.selectedPresetId.value)
        assertNull(pins.presetIdFor(EPISODE_1))
    }

    @Test
    fun heatSimplifiesTheChainButNotTheChoice() = playerTest {
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        device.value = DeviceStatus(thermal = ThermalLevel.CRITICAL)

        assertFalse(engine.profiles.last().isEnabled)
        assertEquals(BuiltInPresets.ANIME_HD.id, player.upscale.selectedPresetId.value)

        settings.setAdaptiveEnabled(false)
        assertEquals(BuiltInPresets.ANIME_HD, engine.profiles.last())
    }

    @Test
    fun anUnchangedChainIsNotAppliedAgain() = playerTest {
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        val applied = engine.profiles.size

        repeat(5) { engine.debugStats.value = DebugStats(renderedFrames = it) }

        assertEquals(applied, engine.profiles.size)
    }

    @Test
    fun theChainStaysAsItIsInTheBackground() = playerTest {
        settings.setBackgroundPlayback(true)
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        lifecycle.stop()
        val applied = engine.profiles.size

        device.value = DeviceStatus(thermal = ThermalLevel.CRITICAL)

        assertEquals(applied, engine.profiles.size)
    }

    @Test
    fun droppedFramesSimplifyTheChainButNotRightAfterReturning() = playerTest {
        settings.setBackgroundPlayback(true)
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        val chosen = engine.profiles.last()
        lifecycle.stop()
        lifecycle.start()

        // The decoder and the effect chain restart on return and drop frames by design.
        dropFrames(from = 0)
        assertEquals(chosen, engine.profiles.last())

        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        dropFrames(from = 100_000)
        assertNotEquals(chosen, engine.profiles.last())
    }

    @Test
    fun aLiveStreamIsRebuiltForHeatButNotForEveryDrop() = playerTest {
        open()
        engine.state.value = engine.state.value.copy(isLive = true)
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)

        dropFrames(from = 0)
        assertEquals(BuiltInPresets.ANIME_HD, engine.profiles.last())

        device.value = DeviceStatus(thermal = ThermalLevel.CRITICAL)
        assertFalse(engine.profiles.last().isEnabled)
    }

    @Test
    fun playingWithoutProcessingHoldsAgainstLaterChanges() = playerTest {
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)

        assertContains(engine.during { player.retryWithoutProcessing() }, "retry")
        detection.value = ContentDetection(ContentClass.ANIME, 1f, "test")
        player.upscale.applyPreset(BuiltInPresets.ANIME_SD.id)

        assertEquals(BuiltInPresets.OFF, engine.profiles.last())
    }

    @Test
    fun playingWithoutProcessingStillWaitsForTheResumeChoice() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open()

        assertEquals(listOf("retry", "pause"), engine.during { player.retryWithoutProcessing() })
    }

    @Test
    fun aLiveShaderReplacesThePresetUntilItIsRemoved() = playerTest {
        open()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        player.upscale.applyShader("test.glsl")
        player.upscale.setShaderParam("strength", 0.5f)

        assertEquals(listOf("test.glsl"), engine.profiles.last().shaderChain)
        assertEquals(mapOf("test.glsl" to mapOf("strength" to 0.5f)), engine.profiles.last().shaderParams)

        player.upscale.applyShader(null)
        assertEquals(BuiltInPresets.ANIME_HD, engine.profiles.last())
    }

    // Tracks

    @Test
    fun theSubtitleShortcutBringsBackTheTrackItTurnedOff() = playerTest {
        open()
        engine.state.update { it.copy(tracks = listOf(subtitle("0:0"), subtitle("1:0", selected = true))) }

        assertEquals(SubtitleToggleResult.DISABLED, player.tracks.toggleSubtitles())
        engine.state.update { it.copy(tracks = listOf(subtitle("0:0"), subtitle("1:0"))) }
        assertEquals(SubtitleToggleResult.ENABLED, player.tracks.toggleSubtitles())

        assertEquals(
            listOf(TrackSelection(null, TrackType.SUBTITLE), TrackSelection("1:0", TrackType.SUBTITLE)),
            engine.selections,
        )
        engine.state.update { it.copy(tracks = emptyList()) }
        assertEquals(SubtitleToggleResult.UNAVAILABLE, player.tracks.toggleSubtitles())
    }

    @Test
    fun aChosenSubtitleLanguageBecomesThePreferredOne() = playerTest {
        open()
        engine.state.update { it.copy(tracks = listOf(subtitle("0:0", language = "ja"))) }

        player.tracks.selectTrack(TrackSelection("0:0", TrackType.SUBTITLE))

        assertEquals("ja", settings.subtitlePreferences.value.preferredLanguage)
        assertEquals("ja", engine.preferences.preferredLanguage)
    }

    @Test
    fun aDownloadedSubtitleCountsOnceTheEngineSwitchesToIt() = playerTest {
        open()
        val attached = test.async { player.attachSubtitle("file:///1.srt", "One") }
        test.runCurrent()
        assertEquals(listOf(ExternalSubtitle("file:///1.srt", "One")), engine.subtitles)
        assertFalse(attached.isCompleted)

        engine.state.update { it.copy(tracks = listOf(subtitle("2:0", selected = true, external = true))) }
        assertTrue(attached.await())

        assertFalse(player.attachSubtitle("file:///2.srt", "Two"))
    }

    // Servers and the local network

    @Test
    fun aServerVideoPlaysInMedia3WithItsSubtitlesAndNeighbours() = playerTest {
        settings.setEngineType(EngineType.FAKE)
        settings.setSubtitlePreferences(SubtitlePreferences(preferredLanguage = "ru"))
        server.folders = mapOf(
            "/Show" to listOf("1.mkv", "2.mkv", "1.en.srt", "1.ru.srt", "2.ru.srt").map {
                NetworkEntry(it, "/Show/$it", isDirectory = false)
            },
        )

        open(NetworkMediaUri("home", "/Show/1.mkv").toString())

        assertEquals(EngineType.MEDIA3, engine.type)
        assertEquals(listOf("1.ru.srt", "1.en.srt"), engine.subtitles.map { it.title })
        assertEquals("2.mkv", player.queue.nextVideo.value?.title)
        assertTrue(player.mayBeLocal)
    }

    @Test
    fun grantedLocalNetworkAccessStartsOver() = playerTest {
        history.record(EPISODE_1, 120_000, DURATION)
        open()
        player.onLocalNetworkDenied()

        assertEquals(listOf("retry", "pause"), engine.during { player.onLocalNetworkGranted() })
        assertFalse(player.localNetworkDenied.value)
    }

    // Transport

    @Test
    fun theSpeedChosenBeforeHoldingReturnsAfterIt() = playerTest {
        settings.setLongPressSpeed(3f)
        open()
        engine.state.update { it.copy(speed = 1.25f) }

        val calls = engine.during {
            player.playback.startSpeedBoost()
            engine.state.update { it.copy(speed = 3f) }
            player.playback.startSpeedBoost()
            player.playback.stopSpeedBoost()
            player.playback.stopSpeedBoost()
        }

        assertEquals(listOf("speed 3.0", "speed 3.0", "speed 1.25"), calls)
        assertFalse(player.playback.speedBoost.value)
    }

    @Test
    fun lockingTheScreenEndsAHeldSpeedUp() = playerTest {
        open()
        player.playback.startSpeedBoost()

        assertEquals(listOf("speed 1.0"), engine.during { player.lockScreen() })
        assertFalse(player.playback.speedBoost.value)
    }

    @Test
    fun oneButtonPlaysAndPauses() = playerTest {
        open()
        playing()
        assertEquals(listOf("pause"), engine.during { assertFalse(player.playback.togglePlay()) })

        engine.state.update { it.copy(isPlaying = false) }
        assertEquals(listOf("play"), engine.during { assertTrue(player.playback.togglePlay()) })
    }

    @Test
    fun relativeSeeksStayInsideTheVideo() = playerTest {
        open()
        playing(positionMs = 5_000)
        engine.state.update { it.copy(isSeekable = true) }
        assertEquals(listOf("seek 0"), engine.during { assertTrue(player.playback.seekBySeconds(-10)) })

        playing(positionMs = DURATION)
        assertEquals(emptyList(), engine.during { assertFalse(player.playback.seekBySeconds(10)) })
        playing(positionMs = DURATION - 10_000)
        assertEquals(listOf("seek $DURATION"), engine.during { player.playback.skipOpeningLength() })
    }

    // Lock, back and reminders

    @Test
    fun backOnALockedScreenOnlyShowsTheUnlockButton() = playerTest {
        open()
        player.lockScreen()
        val hint = player.screenLockState.value.hintKey

        assertTrue(back.back())
        assertNotEquals(hint, player.screenLockState.value.hintKey)
        assertTrue(player.screenLockState.value.locked)

        player.unlockScreen()
        assertFalse(back.back())
    }

    @Test
    fun anErrorUnlocksTheScreen() = playerTest {
        open()
        player.lockScreen()
        engine.state.update { it.copy(status = PlaybackStatus.ERROR) }

        assertFalse(player.screenLockState.value.locked)
    }

    @Test
    fun reopeningAFileAsksForANewSession() = playerTest {
        open()
        player.reopenLocalFile("content://picked", "Picked")
        player.onBack()

        assertEquals(
            listOf(PlayerOutput.OpenVideo("content://picked", "Picked", reselected = true), PlayerOutput.Finished),
            outputs,
        )
    }

    /** Health is measured against real time, so the snapshots must not share a millisecond. */
    private fun PlayerFixture.dropFrames(from: Int) = repeat(20) {
        val mark = TimeSource.Monotonic.markNow()
        while (mark.elapsedNow() < 2.milliseconds) {
            // Busy wait: a delay would only move the virtual clock.
        }
        engine.debugStats.value = DebugStats(videoFps = 24f, droppedFrames = from + it * 100)
    }

    private fun subtitle(
        id: String,
        selected: Boolean = false,
        language: String? = null,
        external: Boolean = false,
    ) = TrackInfo(id, TrackType.SUBTITLE, id, language, selected, external)
}

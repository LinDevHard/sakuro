package com.rinwave.sakuro.core.adaptive

import com.rinwave.sakuro.core.model.DeviceStatus
import com.rinwave.sakuro.core.model.ThermalLevel
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class AdaptiveUpscalerTest {

    private val time = TestTimeSource()
    private val requested = MutableStateFlow(BuiltInPresets.ANIME_HD)
    private val stats = MutableStateFlow(DebugStats(videoFps = 24f))
    private val device = MutableStateFlow(DeviceStatus())
    private val enabled = MutableStateFlow(true)
    private val applied = mutableListOf<UpscaleProfile>()
    private var live = false
    private val upscaler = AdaptiveUpscaler(initial = BuiltInPresets.ANIME_HD, timeSource = time)

    @Test
    fun aHealthyVideoRunsWhatWasAskedWithoutTouchingTheEngine() = adaptiveTest {
        play(seconds = 5)

        assertEquals(emptyList(), applied)
        assertNull(upscaler.status.value.decision.reason)
    }

    @Test
    fun droppedFramesLightenTheChainAndHealthyOnesBringItBack() = adaptiveTest {
        play(seconds = 2, dropped = 24)
        assertIs<AdaptiveReason.FrameDrops>(upscaler.status.value.decision.reason)
        assertFalse(upscaler.applied == BuiltInPresets.ANIME_HD)

        play(seconds = 20)
        assertEquals(BuiltInPresets.ANIME_HD, upscaler.applied)
        assertEquals(upscaler.applied, applied.last())
    }

    @Test
    fun switchingAdaptationOffRunsTheRequestedProfile() = adaptiveTest {
        device.value = DeviceStatus(thermal = ThermalLevel.CRITICAL)
        assertFalse(upscaler.applied.isEnabled)

        enabled.value = false
        assertEquals(BuiltInPresets.ANIME_HD, upscaler.applied)
        assertNull(upscaler.status.value.decision.reason)
    }

    @Test
    fun nothingChangesWhileHiddenAndDropsRightAfterReturningAreIgnored() = adaptiveTest {
        upscaler.onHidden()
        device.value = DeviceStatus(powerSaveMode = true)
        play(seconds = 5, dropped = 24)
        device.value = DeviceStatus()
        assertEquals(emptyList(), applied)

        upscaler.onShown()
        play(seconds = 2, dropped = 24)
        assertEquals(emptyList(), applied)

        play(seconds = 2, dropped = 24)
        assertFalse(applied.isEmpty())
    }

    @Test
    fun aLiveStreamIsRebuiltAtMostOnceAMinuteUnlessItIsHeatOrTheUser() = adaptiveTest {
        live = true
        requested.value = BuiltInPresets.ANIME_SD
        play(seconds = 50, dropped = 24)
        assertEquals(listOf(BuiltInPresets.ANIME_SD), applied)

        play(seconds = 10, dropped = 24)
        assertEquals(2, applied.size)
        assertFalse(applied.last().isEnabled)

        play(seconds = 30)
        assertEquals(2, applied.size)

        requested.value = BuiltInPresets.ANIME_HD
        assertEquals(3, applied.size)
        device.value = DeviceStatus(thermal = ThermalLevel.CRITICAL)
        assertEquals(4, applied.size)
    }

    @Test
    fun aLevelWithNothingToRemoveIsNotAChange() = adaptiveTest {
        device.value = DeviceStatus(powerSaveMode = true)

        val status = upscaler.status.value
        assertEquals(1, status.decision.level)
        assertFalse(status.isChanged)
        assertFalse(status.isDeferred)
        assertEquals(emptyList(), applied)
    }

    @Test
    fun aDeferredLiveDecisionLeavesTheAppliedStateAlone() = adaptiveTest {
        live = true
        requested.value = BuiltInPresets.ANIME_SD
        device.value = DeviceStatus(powerSaveMode = true)

        val waiting = upscaler.status.value
        assertTrue(waiting.isDeferred)
        assertFalse(waiting.isChanged)
        assertNull(waiting.appliedReason)

        play(seconds = 60)
        val reduced = upscaler.status.value
        assertTrue(reduced.isChanged)
        assertEquals(AdaptiveReason.PowerSave, reduced.appliedReason)

        // The cause is gone, but the engine still runs the lighter chain.
        device.value = DeviceStatus()
        val recovering = upscaler.status.value
        assertNull(recovering.decision.reason)
        assertTrue(recovering.isChanged)
        assertEquals(1, recovering.appliedLevel)
        assertEquals(AdaptiveReason.PowerSave, recovering.appliedReason)

        play(seconds = 60)
        assertEquals(UpscaleStatus.unchanged(BuiltInPresets.ANIME_SD), upscaler.status.value)
    }

    @Test
    fun aResetStartsFromTheProfileTheEngineWasGiven() = adaptiveTest {
        play(seconds = 2, dropped = 24)
        applied.clear()

        upscaler.reset(BuiltInPresets.OFF)
        assertEquals(UpscaleStatus.unchanged(BuiltInPresets.OFF), upscaler.status.value)
        requested.value = BuiltInPresets.OFF

        assertEquals(emptyList(), applied)
        assertEquals(0, upscaler.status.value.decision.level)
    }

    /** One snapshot a second, each with [dropped] of the 24 frames lost. */
    private fun play(seconds: Int, dropped: Int = 0) = repeat(seconds) {
        time += 1.seconds
        val previous = stats.value
        stats.value = previous.copy(
            droppedFrames = previous.droppedFrames + dropped,
            renderedFrames = (previous.renderedFrames ?: 0) + 24,
        )
    }

    private fun adaptiveTest(body: TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            upscaler.run(requested, stats, device, enabled, isLive = { live }, applyProfile = { applied += it })
        }
        body()
    }
}

package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.adaptive.AdaptiveController
import com.rinwave.sakuro.core.adaptive.AdaptiveReason
import com.rinwave.sakuro.core.adaptive.UpscaleStatus
import com.rinwave.sakuro.core.adaptive.degradedTo
import com.rinwave.sakuro.core.model.DisplayLimitStatus
import com.rinwave.sakuro.core.model.ThermalLevel
import com.rinwave.sakuro.core.model.UpscalePass
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.UpscaleRuntimeState
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProcessingNoticeTest {

    private val requested = UpscaleProfile(
        id = "quality",
        name = "Quality",
        passes = listOf(UpscalePass.Upscale(2f)),
        shaderChain = listOf("ravu-r3.hook"),
    )

    @Test
    fun `adaptive degradation remains visible while processing is reduced`() {
        val notice = processingNotice(
            status = reduced(
                to = requested.copy(shaderChain = listOf("CAS.glsl")),
                level = 1,
                reason = AdaptiveReason.Thermal(ThermalLevel.MODERATE),
            ),
            stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.APPLIED),
        )

        val adaptive = assertIs<ProcessingNotice.Adaptive>(notice)
        assertEquals(1, adaptive.level)
        assertEquals(AdaptiveReason.Thermal(ThermalLevel.MODERATE), adaptive.reason)
        assertEquals(ProcessingOutcome.REDUCED, adaptive.outcome)
    }

    @Test
    fun `adaptive notice says disabled when no processing remains`() {
        val notice = processingNotice(
            status = reduced(
                to = requested.copy(passes = emptyList(), shaderChain = emptyList()),
                level = 2,
                reason = AdaptiveReason.FrameDrops(14f),
            ),
            stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.INACTIVE),
        )

        val adaptive = assertIs<ProcessingNotice.Adaptive>(notice)
        assertEquals(ProcessingOutcome.DISABLED, adaptive.outcome)
    }

    @Test
    fun `runtime passthrough takes priority and exposes the engine reason`() {
        val notice = processingNotice(
            status = UpscaleStatus.unchanged(requested),
            stats = DebugStats(
                upscaleRuntimeState = UpscaleRuntimeState.PASSTHROUGH,
                upscaleRuntimeReason = "FP16 unavailable",
            ),
        )

        val unavailable = assertIs<ProcessingNotice.RuntimeFallback>(notice)
        assertEquals(UpscaleRuntimeState.PASSTHROUGH, unavailable.state)
        assertEquals("FP16 unavailable", unavailable.reason)
    }

    @Test
    fun `pending shader graph is visible until configuration finishes`() {
        val notice = processingNotice(
            status = UpscaleStatus.unchanged(requested),
            stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.PENDING),
        )

        assertIs<ProcessingNotice.RuntimePending>(notice)
    }

    @Test
    fun `screen limit is reported when nothing more serious is going on`() {
        val limit = DisplayLimitStatus(DisplayLimitStatus.Kind.SKIPPED, 2f, 1f, 1080)
        val notice = processingNotice(
            status = UpscaleStatus.unchanged(requested),
            stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.APPLIED, upscaleDisplayLimit = limit),
        )

        assertEquals(ProcessingNotice.DisplayLimited(limit), notice)
    }

    @Test
    fun `a runtime fallback outranks the screen limit`() {
        val notice = processingNotice(
            status = UpscaleStatus.unchanged(requested),
            stats = DebugStats(
                upscaleRuntimeState = UpscaleRuntimeState.PASSTHROUGH,
                upscaleDisplayLimit = DisplayLimitStatus(DisplayLimitStatus.Kind.LIMITED, 2f, 1.5f, 1080),
            ),
        )

        assertIs<ProcessingNotice.RuntimeFallback>(notice)
    }

    @Test
    fun `healthy applied processing has no notice`() {
        val notice = processingNotice(
            status = UpscaleStatus.unchanged(requested),
            stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.APPLIED),
        )

        assertNull(notice)
    }

    @Test
    fun `reporter logs only transitions and includes requested and applied chains`() {
        val messages = mutableListOf<String>()
        val reporter = ProcessingStatusReporter(messages::add)
        val status = reduced(
            to = requested.copy(passes = emptyList(), shaderChain = emptyList()),
            level = 2,
            reason = AdaptiveReason.FrameDrops(14f),
        )
        val stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.INACTIVE)

        reporter.report(status, stats)
        reporter.report(status, stats)

        assertEquals(1, messages.size)
        assertTrue(messages.single().contains("L2"))
        assertTrue(messages.single().contains("frame drops 14.0%"))
        assertTrue(messages.single().contains("requested=Quality[ravu-r3.hook]"))
        assertTrue(messages.single().contains("applied=Quality[off]"))
    }

    @Test
    fun `reporter records recovery after a degraded state`() {
        val messages = mutableListOf<String>()
        val reporter = ProcessingStatusReporter(messages::add)
        reporter.report(
            reduced(
                to = requested.copy(passes = emptyList(), shaderChain = emptyList()),
                level = 2,
                reason = AdaptiveReason.PowerSave,
            ),
            DebugStats(upscaleRuntimeState = UpscaleRuntimeState.INACTIVE),
        )

        reporter.report(
            UpscaleStatus.unchanged(requested),
            DebugStats(upscaleRuntimeState = UpscaleRuntimeState.APPLIED),
        )

        assertEquals(2, messages.size)
        assertTrue(messages.last().contains("recovered"))
    }

    @Test
    fun `runtime driver reason is normalized to one log line`() {
        val messages = mutableListOf<String>()
        val reporter = ProcessingStatusReporter(messages::add)

        reporter.report(
            UpscaleStatus.unchanged(requested),
            DebugStats(
                upscaleRuntimeState = UpscaleRuntimeState.PASSTHROUGH,
                upscaleRuntimeReason = "shader link failed:\nversion mismatch",
            ),
        )

        assertEquals(1, messages.size)
        assertTrue('\n' !in messages.single())
        assertTrue(messages.single().contains("shader link failed: version mismatch"))
    }

    @Test
    fun `a level that changes nothing in the preset is not reported`() {
        val unchanged = listOf(
            BuiltInPresets.OFF to 1,
            BuiltInPresets.OFF to 3,
            BuiltInPresets.ANIME_HD to 1,
            BuiltInPresets.ANIME_HD to 2,
            BuiltInPresets.LIVE_ACTION_LIGHT to 1,
        )
        unchanged.forEach { (preset, level) ->
            val status = applied(preset, level)
            assertNull(processingNotice(status, DebugStats()), "${preset.name} L$level")
            assertEquals("L$level power save (nothing to reduce)", status.technicalText())
        }

        val disabled = processingNotice(applied(BuiltInPresets.ANIME_HD, 3), DebugStats())
        assertEquals(ProcessingOutcome.DISABLED, assertIs<ProcessingNotice.Adaptive>(disabled).outcome)
        val lighter = processingNotice(applied(BuiltInPresets.ANIME_SD, 1), DebugStats())
        assertEquals(ProcessingOutcome.REDUCED, assertIs<ProcessingNotice.Adaptive>(lighter).outcome)
    }

    @Test
    fun `a deferred decision is not reported until the engine gets it`() {
        val preset = BuiltInPresets.ANIME_SD
        val waiting = UpscaleStatus(decision = applied(preset, 2).decision, applied = preset)

        assertNull(processingNotice(waiting, DebugStats()))
        assertEquals("L2 power save (waiting, running L0)", waiting.technicalText())
    }

    @Test
    fun `a deferred recovery is still reported as reduced`() {
        val preset = BuiltInPresets.ANIME_SD
        val recovering = applied(preset, 2).copy(decision = UpscaleStatus.unchanged(preset).decision)

        assertEquals(
            ProcessingNotice.Adaptive(2, AdaptiveReason.PowerSave, ProcessingOutcome.REDUCED),
            processingNotice(recovering, DebugStats()),
        )
        assertEquals("L0 (waiting, running L2)", recovering.technicalText())
    }

    @Test
    fun `a smaller factor that the screen limit hides is reported as the screen limit`() {
        val preset = UpscaleProfile(id = "x2", name = "x2", passes = listOf(UpscalePass.Upscale(2f)))
        val limit = DisplayLimitStatus(DisplayLimitStatus.Kind.LIMITED, 1.5f, 1.3f, 1400)
        val stats = DebugStats(upscaleRuntimeState = UpscaleRuntimeState.APPLIED, upscaleDisplayLimit = limit)

        assertEquals(ProcessingNotice.DisplayLimited(limit), processingNotice(applied(preset, 2), stats))
        // Here the adaptive step also removed the sharpening, which the limit does not touch.
        val sharpened = preset.copy(passes = preset.passes + UpscalePass.Sharpen(0.5f))
        assertIs<ProcessingNotice.Adaptive>(processingNotice(applied(sharpened, 2), stats))
    }

    /** The engine runs [to] instead of the requested profile. */
    private fun reduced(to: UpscaleProfile, level: Int, reason: AdaptiveReason, from: UpscaleProfile = requested) =
        UpscaleStatus(
            decision = AdaptiveController.Decision(from, to, level, reason),
            applied = to,
            appliedLevel = level,
            appliedReason = reason,
        )

    private fun applied(preset: UpscaleProfile, level: Int) =
        reduced(preset.degradedTo(level), level, AdaptiveReason.PowerSave, from = preset)
}

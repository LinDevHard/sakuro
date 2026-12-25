package com.rinwave.sakuro.core.adaptive

import com.rinwave.sakuro.core.model.DeviceStatus
import com.rinwave.sakuro.core.model.PlaybackHealth
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.DebugStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlin.time.TimeSource

/**
 * The adaptive loop of one video (docs/architecture.md §5): takes the profile the user wants and
 * decides which one the engine runs. [initial] is what the engine already runs.
 */
class AdaptiveUpscaler(initial: UpscaleProfile, timeSource: TimeSource = TimeSource.Monotonic) {

    private val controller = AdaptiveController()
    private val healthTracker = PlaybackHealthTracker(timeSource)
    private val backgroundGate = BackgroundAdaptiveGate(timeSource = timeSource)
    private val liveChangeLimiter = LiveChainChangeLimiter(timeSource = timeSource)
    private var lastRequested: UpscaleProfile? = null

    /** What the engine runs now. */
    var applied: UpscaleProfile = initial
        private set

    val decision: StateFlow<AdaptiveController.Decision?>
        field = MutableStateFlow<AdaptiveController.Decision?>(null)

    /** No picture is shown: frame statistics mean nothing and the chain is left alone. */
    fun onHidden() = backgroundGate.onBackground()

    fun onShown() = backgroundGate.onForeground()

    /** Starts the measurements over, with the engine running [profile]. */
    fun reset(profile: UpscaleProfile) {
        controller.reset()
        healthTracker.reset()
        applied = profile
    }

    /**
     * Recomputes the decision on every [stats] snapshot and on any change of the other inputs.
     * [apply] re-prepares the player, so it is called only on a real chain change.
     * With [enabled] off the requested profile runs as it is.
     */
    @Suppress("LongParameterList")
    suspend fun run(
        requested: Flow<UpscaleProfile>,
        stats: Flow<DebugStats>,
        device: Flow<DeviceStatus>,
        enabled: Flow<Boolean>,
        isLive: () -> Boolean,
        apply: (UpscaleProfile) -> Unit,
    ) {
        combine(requested, stats, device) { profile, snapshot, status ->
            // Always advance the tracker so its drop counter stays in step; use the result only
            // when the stats describe real on-screen playback.
            val health = healthTracker.update(snapshot)
            Inputs(profile, status, if (backgroundGate.trustsFrameStats) health else PlaybackHealth())
        }.filter {
            // Hidden: keep the last decision; the engine would only defer a rebuild anyway.
            backgroundGate.acceptsDecisions
        }.combine(enabled, ::decide).collect { next ->
            decision.value = next
            val userDriven = next.requested != lastRequested
            lastRequested = next.requested
            if (next.effective != applied &&
                liveChangeLimiter.allow(
                    live = isLive(),
                    userDriven = userDriven,
                    thermal = next.reason is AdaptiveReason.Thermal,
                )
            ) {
                applied = next.effective
                apply(next.effective)
            }
        }
    }

    private fun decide(inputs: Inputs, adaptive: Boolean): AdaptiveController.Decision {
        if (adaptive) return controller.update(inputs.requested, inputs.device, inputs.health)
        // The toggle is off — apply the selected preset without degradation (clean quality
        // measurements). Reset, so that on re-enable the streak/level start over.
        controller.reset()
        return AdaptiveController.Decision(requested = inputs.requested, effective = inputs.requested, level = 0)
    }

    private data class Inputs(
        val requested: UpscaleProfile,
        val device: DeviceStatus,
        val health: PlaybackHealth,
    )
}

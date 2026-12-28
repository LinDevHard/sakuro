package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.adaptive.AdaptiveReason
import com.rinwave.sakuro.core.adaptive.UpscaleStatus
import com.rinwave.sakuro.core.model.DisplayLimitStatus
import com.rinwave.sakuro.core.model.UpscalePass
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.model.describe
import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.UpscaleRuntimeState

internal enum class ProcessingOutcome { REDUCED, DISABLED }

internal sealed interface ProcessingNotice {
    data class Adaptive(
        val level: Int,
        val reason: AdaptiveReason,
        val outcome: ProcessingOutcome,
    ) : ProcessingNotice

    data object RuntimePending : ProcessingNotice

    /** The screen limit reduced or dropped the upscale; informational, shown briefly. */
    data class DisplayLimited(val status: DisplayLimitStatus) : ProcessingNotice

    data class RuntimeFallback(
        val state: UpscaleRuntimeState,
        val reason: String?,
    ) : ProcessingNotice
}

/**
 * What to tell the user about the picture they really see: the engine's own report comes first,
 * then the profile it was given. A recommendation that changes nothing or still waits is not news.
 */
internal fun processingNotice(status: UpscaleStatus, stats: DebugStats): ProcessingNotice? {
    val adaptiveReason = status.appliedReason
    return when {
        stats.upscaleRuntimeState == UpscaleRuntimeState.PASSTHROUGH ||
            stats.upscaleRuntimeState == UpscaleRuntimeState.DEGRADED -> {
            ProcessingNotice.RuntimeFallback(stats.upscaleRuntimeState, stats.upscaleRuntimeReason)
        }
        adaptiveReason != null && status.isChanged && !status.isHiddenBy(stats.upscaleDisplayLimit) ->
            ProcessingNotice.Adaptive(
                level = status.appliedLevel,
                reason = adaptiveReason,
                outcome = if (status.applied.isEnabled) ProcessingOutcome.REDUCED else ProcessingOutcome.DISABLED,
            )
        stats.upscaleRuntimeState == UpscaleRuntimeState.PENDING -> ProcessingNotice.RuntimePending
        else -> stats.upscaleDisplayLimit?.let { ProcessingNotice.DisplayLimited(it) }
    }
}

/**
 * The screen limit cuts the requested and the applied upscale down to the same factor, so an
 * adaptive change of that factor alone does not change the picture.
 */
private fun UpscaleStatus.isHiddenBy(limit: DisplayLimitStatus?): Boolean {
    val appliedFactor = applied.upscaleFactor() ?: return false
    // Another factor means that the stats still describe the previous chain.
    if (limit?.requestedFactor != appliedFactor) return false
    val requested = decision.requested
    return requested.copy(passes = requested.passes.withUpscaleFactor(appliedFactor)) == applied
}

private fun UpscaleProfile.upscaleFactor(): Float? =
    passes.filterIsInstance<UpscalePass.Upscale>().firstOrNull()?.factor

private fun List<UpscalePass>.withUpscaleFactor(factor: Float): List<UpscalePass> =
    map { if (it is UpscalePass.Upscale) it.copy(factor = factor) else it }

/** The controller's state for the debug overlay, including advice that has no visible effect. */
internal fun UpscaleStatus.technicalText(): String? {
    if (decision.level == 0 && !isDeferred) return null
    val note = when {
        isDeferred -> "(waiting, running L$appliedLevel)"
        !isChanged -> "(nothing to reduce)"
        else -> null
    }
    return listOfNotNull("L${decision.level}", decision.reason?.technicalText(), note).joinToString(" ")
}

/** Emits one technical log line per visible status transition, never per stats sample. */
internal class ProcessingStatusReporter(private val log: (String) -> Unit) {
    private var lastSnapshot: Snapshot? = null

    fun report(status: UpscaleStatus, stats: DebugStats) {
        val snapshot = Snapshot(
            notice = processingNotice(status, stats),
            requested = status.decision.requested.summary(),
            recommended = status.decision.recommended.summary(),
            applied = status.applied.summary(),
            runtimeState = stats.upscaleRuntimeState,
        )
        if (snapshot == lastSnapshot) return

        val previous = lastSnapshot
        lastSnapshot = snapshot
        when {
            snapshot.notice != null -> log(snapshot.message(snapshot.notice))
            previous?.notice != null -> log(
                "processing recovered; ${snapshot.profiles}",
            )
        }
    }

    private data class Snapshot(
        val notice: ProcessingNotice?,
        val requested: String,
        val recommended: String,
        val applied: String,
        val runtimeState: UpscaleRuntimeState,
    ) {
        val profiles: String get() = "requested=$requested; recommended=$recommended; applied=$applied"

        fun message(current: ProcessingNotice): String = when (current) {
            is ProcessingNotice.Adaptive -> "processing L${current.level} ${current.reason.technicalText()}; " +
                "outcome=${current.outcome.name.lowercase()}; runtime=$runtimeState; $profiles"
            is ProcessingNotice.RuntimeFallback -> "processing runtime ${runtimeState.name.lowercase()}: " +
                "${current.reason?.singleLine() ?: "unknown reason"}; $profiles"
            ProcessingNotice.RuntimePending -> "processing runtime pending; $profiles"
            is ProcessingNotice.DisplayLimited -> "processing screen limit ${current.status.kind.name.lowercase()}: " +
                "×${current.status.requestedFactor ?: "chain"} → ×${current.status.effectiveFactor} " +
                "(screen ${current.status.screenHeight}p); $profiles"
        }
    }
}

private fun String.singleLine(): String = trim().replace(Regex("\\s+"), " ")

internal fun AdaptiveReason.technicalText(): String = when (this) {
    is AdaptiveReason.Thermal -> "thermal ${level.name.lowercase()}"
    is AdaptiveReason.FrameDrops -> "frame drops $percent%"
    AdaptiveReason.PowerSave -> "power save"
    is AdaptiveReason.LowBattery -> "battery $percent%"
}

private fun UpscaleProfile.summary(): String {
    val chain = when {
        shaderChain.isNotEmpty() -> shaderChain.joinToString(" → ")
        passes.isNotEmpty() -> passes.joinToString(" → ") { it.describe() }
        else -> "off"
    }
    return "$name[$chain]"
}

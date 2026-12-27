package com.rinwave.sakuro.core.adaptive

import com.rinwave.sakuro.core.model.UpscaleProfile

/**
 * The three profiles of a video, which may all differ: the one the user chose
 * ([AdaptiveController.Decision.requested]), the one the controller advises
 * ([AdaptiveController.Decision.recommended]) and the one the engine was given ([applied]).
 * What the GPU really did with [applied] is reported by the engine in `DebugStats`.
 */
data class UpscaleStatus(
    /** The latest decision; on a live stream it may still wait to be applied. */
    val decision: AdaptiveController.Decision,
    /** The profile the engine was given last. */
    val applied: UpscaleProfile,
    /** The degradation level [applied] comes from. */
    val appliedLevel: Int = 0,
    /** Why [applied] is lighter than the user's choice; outlives the cause while a recovery waits. */
    val appliedReason: AdaptiveReason? = null,
) {
    /** The engine runs something else than the user chose. */
    val isChanged: Boolean get() = applied != decision.requested

    /** The recommendation is not applied yet ([LiveChainChangeLimiter]). */
    val isDeferred: Boolean get() = applied != decision.recommended

    /** The status after [next], which the engine either already matches or is [apply]ed to now. */
    internal fun advance(next: AdaptiveController.Decision, apply: Boolean): UpscaleStatus =
        if (apply || next.recommended == applied) {
            UpscaleStatus(next, next.recommended, next.level, next.reason)
        } else {
            copy(decision = next)
        }

    companion object {
        /** The engine runs exactly what was asked for. */
        fun unchanged(profile: UpscaleProfile) = UpscaleStatus(
            decision = AdaptiveController.Decision(requested = profile, recommended = profile, level = 0),
            applied = profile,
        )
    }
}

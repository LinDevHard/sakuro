package com.rinwave.sakuro.engine.media3

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.rinwave.sakuro.core.model.DisplayLimitStatus
import com.rinwave.sakuro.core.model.DisplaySize
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.core.upscale.DisplayUpscaleLimit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The effect chain of the player: built from the profile, the source size and the screen limit. */
@OptIn(UnstableApi::class)
internal class UpscaleChain(
    private val context: Context,
    private val player: ExoPlayer,
    private val state: MutableStateFlow<PlayerState>,
    private val scope: CoroutineScope,
) {
    var profile: UpscaleProfile = BuiltInPresets.OFF

    /**
     * For adaptive streams the chain is sized from the best variant, not the one currently
     * decoding: ABR switches would otherwise rebuild the chain (= re-prepare and rebuffer),
     * and the rebuffer would push ABR down again.
     */
    var adaptiveSourceSize: Pair<Int, Int>? = null

    /** Off until the player opts in, so benchmarks stay unlimited. */
    var displayLimitEnabled = false
    var displayLimitStatus: DisplayLimitStatus? = null
        private set

    var telemetry = EffectChainTelemetry()
        private set

    /** Source height used when the current effect chain was built; 0 means unknown. */
    private val effectSourceSize = EffectSourceSize()

    /** Before/after stages wrapped around every non-empty upscale chain. */
    private val compare = UpscaleCompare()
    private var stagesInstalled = false

    /** The profile the running effects show, and the way to change its values in place. */
    private var installedProfile: UpscaleProfile? = null
    private var liveParams = LiveShaderParams()
    private var refreshJob: Job? = null
    private var refreshNudge = 1L
    private var surfaceSize: Size? = null

    /** The current chain was sized from a real source height. */
    val hasKnownSize: Boolean get() = effectSourceSize.hasKnownSize

    /** Whether the chain was built for another source than one of [height] (or its best variant). */
    fun needsRebuild(height: Int): Boolean = effectSourceSize.needsRebuild(adaptiveSourceSize?.second ?: height)

    /** Takes effect on the next prepare. */
    fun install() {
        val sourceWidth = adaptiveSourceSize?.first ?: state.value.videoWidth
        val sourceHeight = adaptiveSourceSize?.second ?: state.value.videoHeight
        val limit = if (displayLimitEnabled) {
            DisplayUpscaleLimit.apply(profile, sourceWidth, sourceHeight, physicalDisplaySize())
        } else {
            null
        }
        displayLimitStatus = limit?.status
        val awaitingSize = displayLimitEnabled && (sourceWidth <= 0 || sourceHeight <= 0)
        val unlimited = if (awaitingSize) DisplayUpscaleLimit.pendingProfile(profile) else profile
        val built = UpscaleEffectChain.build(
            context,
            limit?.profile ?: unlimited,
            sourceHeight,
            chainTargetSize = limit?.let { Size(it.screenWidth, it.screenHeight) },
        )
        // Until the source size is known the limit cannot be decided, so a limited
        // chain must be rebuilt once the first frame size arrives.
        val sourceDependent = built.sourceDependent || (displayLimitEnabled && profile.isEnabled)
        effectSourceSize.onEffectsBuilt(if (sourceDependent) sourceHeight else -1)
        telemetry = built.telemetry
        installedProfile = profile
        liveParams = built.liveParams
        // The compare stages are pass-throughs until a split is set, so they ride along always:
        // toggling the comparison must not re-prepare.
        stagesInstalled = built.effects.isNotEmpty()
        val effects = if (stagesInstalled) {
            listOf(compare.captureEffect) + built.effects + compare.mergeEffect
        } else {
            built.effects
        }
        runCatching {
            player.setVideoEffects(effects)
        }.onFailure {
            built.telemetry.fail(it.message ?: it.javaClass.simpleName)
            state.update { s -> s.copy(errorMessage = "Failed to apply effects: ${it.message}") }
        }
    }

    /**
     * Switches the running effects to [next] when it differs only in `DYNAMIC` shader params: the
     * next frame shows them and playback goes on. False — the chain needs a rebuild.
     */
    fun updateParams(next: UpscaleProfile): Boolean {
        val current = installedProfile ?: return false
        if (!liveParams.update(current, next)) return false
        installedProfile = next
        profile = next
        redrawStillFrame()
        return true
    }

    /**
     * Drops the frames still inside the effect chain, before it changes. Media3 (1.12.0-rc02)
     * replaces the chain only after the frames it already accepted, and [ExoPlayer.stop] cuts
     * them off: the next change then waits for them on the playback thread forever. Only a seek
     * flushes the chain, and Media3 skips a seek to the current millisecond.
     */
    fun flushFrames(positionMs: Long) {
        if (player.playbackState == Player.STATE_IDLE) return
        player.seekTo(if (positionMs > 0) positionMs - 1 else 1)
    }

    fun setCompareSplit(split: Float) {
        if (split == compare.split) return
        compare.split = split
        if (stagesInstalled) redrawStillFrame()
    }

    /**
     * The window changed its size (rotation, picture-in-picture). Media3 draws the next frames at
     * the new size by itself; only a still frame keeps the old one. The chain stays: a re-prepare
     * would show black until the first new frame.
     */
    fun onSurfaceSizeChanged(width: Int, height: Int) {
        // The surface is gone, not resized: it may come back with the same size.
        if (width <= 0 || height <= 0) return
        val size = Size(width, height)
        val resized = surfaceSize != null && surfaceSize != size
        surfaceSize = size
        if (resized) redrawStillFrame()
    }

    /**
     * A frame that stands still does not go through the chain again by itself: re-render it once
     * the changes settle for a moment (trailing throttle, so the last one wins).
     */
    private fun redrawStillFrame() {
        if (player.isPlaying || refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            delay(REDRAW_DELAY_MS)
            when {
                player.isPlaying -> Unit
                player.playbackState == Player.STATE_READY -> {
                    // ExoPlayer ignores a seek to the current position; nudge by 1 ms, alternating
                    // the direction so repeated refreshes do not walk the position.
                    refreshNudge = -refreshNudge
                    player.seekTo((player.currentPosition + refreshNudge).coerceAtLeast(0))
                }
                // No frame starts at the very end: step back far enough to meet the last one.
                player.playbackState == Player.STATE_ENDED ->
                    player.seekTo((player.currentPosition - LAST_FRAME_MS).coerceAtLeast(0))
            }
        }
    }

    /**
     * The panel's native mode, not the window: Android TV often renders UI (and
     * the SurfaceView) at 1080p on a 4K panel while video is shown at 4K.
     */
    private fun physicalDisplaySize(): DisplaySize? {
        val display = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val mode = display.mode
        return DisplaySize(mode.physicalWidth, mode.physicalHeight)
    }

    private companion object {
        const val REDRAW_DELAY_MS = 120L

        /** Longer than one frame at 10 fps and faster. */
        const val LAST_FRAME_MS = 100L
    }
}

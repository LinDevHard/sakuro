package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.detect.ClassificationRequest
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.ContentDetection
import com.rinwave.sakuro.core.model.DeviceStatus
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.PlaybackHealth
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.PlaybackHealthTracker
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.upscale.AdaptiveController
import com.rinwave.sakuro.core.upscale.AdaptiveReason
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.core.upscale.DeviceStatusMonitor
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.UserShaderStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Processing of one video: what the user chose (a preset, a pinned preset, a live shader or
 * nothing) and what the engine runs after the adaptive loop. Creating it sets the engine up for
 * the first frame; [start] begins following the settings, the device and the frame statistics.
 */
@Suppress("LongParameterList")
internal class UpscaleSession(
    private val media: MediaSource,
    private val engine: PlayerEngine,
    private val engineType: EngineType,
    private val settings: SakuroSettings,
    presetStores: PresetStores,
    userShaderStore: UserShaderStore,
    private val contentClassifier: ContentClassifier,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val scope: CoroutineScope,
) {
    private val userPresets = presetStores.user
    private val pinnedPresets = presetStores.pinned

    val processingDisabled: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** "Auto" + built-in + user presets (docs/product/features.md §2.2). */
    val presets: StateFlow<List<UpscaleProfile>> = userPresets.presets
        .map { user -> listOf(AUTO_PRESET) + BuiltInPresets.all + user }
        .stateIn(scope, SharingStarted.Eagerly, listOf(AUTO_PRESET) + BuiltInPresets.all + userPresets.presets.value)

    /** The user's choice (including "auto"); the actually applied chain may differ. */
    val selectedPresetId: StateFlow<String>
        field = MutableStateFlow(initialPresetId())

    /**
     * A shader applied straight from the player, without saving a preset:
     * the chain is a single file and its `//!PARAM` values can be moved while
     * the video plays. Null — the selected preset is in charge.
     */
    val liveShader: StateFlow<LiveShader?>
        field = MutableStateFlow<LiveShader?>(null)

    /** What the user picked: a live shader wins over the preset while it is set. */
    private data class Selection(val presetId: String, val live: LiveShader?, val bypass: Boolean = false)

    private val selection = combine(selectedPresetId, liveShader, processingDisabled) { id, live, bypass ->
        Selection(id, live, bypass)
    }

    /** Shaders that can be applied live: imported files plus the bundled registry. */
    val shaderFiles: StateFlow<List<String>> = userShaderStore.shaders
        .map { imported -> imported + BundledShaders.all.map { it.fileName }.filterNot { it in imported } }
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            userShaderStore.shaders.value +
                BundledShaders.all.map { it.fileName }.filterNot { it in userShaderStore.shaders.value },
        )

    /**
     * The preset is pinned to this file (docs/product/features.md §1.3): the sheet's choice changes the pin,
     * not the global default.
     */
    val isPinned: StateFlow<Boolean> = pinnedPresets.pins
        .map { media.uri in it }
        .stateIn(scope, SharingStarted.Eagerly, media.uri in pinnedPresets.pins.value)

    val detection: StateFlow<ContentDetection>
        field = MutableStateFlow(ContentDetection.UNKNOWN)

    val adaptiveDecision: StateFlow<AdaptiveController.Decision?>
        field = MutableStateFlow<AdaptiveController.Decision?>(null)

    private val adaptiveController = AdaptiveController()
    private val healthTracker = PlaybackHealthTracker()
    private val backgroundGate = BackgroundAdaptiveGate()
    private val liveChangeLimiter = LiveChainChangeLimiter()
    private var lastRequestedProfile: UpscaleProfile? = null
    private var appliedProfile: UpscaleProfile
    private var viewportWidth = 0
    private var viewportHeight = 0

    init {
        appliedProfile = resolveUserProfile(Selection(selectedPresetId.value, null), detection.value)
        engine.setUpscaleDisplayLimit(settings.upscaleDisplayLimit.value)
        engine.applyUpscale(appliedProfile)
    }

    fun start() {
        scope.launch { settings.upscaleDisplayLimit.collect { engine.setUpscaleDisplayLimit(it) } }
        scope.launch {
            contentClassifier.classify(ClassificationRequest(uri = media.uri, title = media.title))
                .collect { detection.value = it }
        }
        scope.launch { runAdaptiveLoop() }
    }

    /** No picture is shown: frame statistics mean nothing and the chain is left alone. */
    fun onHidden() = backgroundGate.onBackground()

    fun onShown() = backgroundGate.onForeground()

    /**
     * The adaptive loop (docs/architecture.md §5): the decision is recomputed on every
     * debug-stats snapshot and on any change of preset/class/device state.
     */
    private suspend fun runAdaptiveLoop() {
        combine(
            engine.debugStats,
            deviceStatusMonitor.status,
            selection,
            detection,
            userPresets.presets,
        ) { stats, device, current, detection, _ ->
            // Always advance the tracker so its drop counter stays in step; use the result only
            // when the stats describe real on-screen playback.
            val health = healthTracker.update(stats)
            AdaptiveInputs(
                resolveUserProfile(current, detection),
                device,
                if (backgroundGate.trustsFrameStats) health else PlaybackHealth(),
            )
        }.filter {
            // Hidden: keep the last decision; the engine would only defer a rebuild anyway.
            backgroundGate.acceptsDecisions
        }.combine(settings.adaptiveEnabled) { inputs, adaptive ->
            if (adaptive) {
                adaptiveController.update(inputs.user, inputs.device, inputs.health)
            } else {
                // The toggle is off — apply the selected preset without degradation
                // (clean quality measurements). We reset the controller so that on
                // re-enable the streak/level start over.
                adaptiveController.reset()
                AdaptiveController.Decision(
                    requested = inputs.user,
                    effective = inputs.user,
                    level = 0,
                    reason = null,
                )
            }
        }.collect { decision ->
            adaptiveDecision.value = decision
            // applyUpscale on a prepared player = re-prepare,
            // so we poke the engine only on a real chain change.
            val userDriven = decision.requested != lastRequestedProfile
            lastRequestedProfile = decision.requested
            if (decision.effective != appliedProfile &&
                liveChangeLimiter.allow(
                    live = engine.state.value.isLive,
                    userDriven = userDriven,
                    thermal = decision.reason is AdaptiveReason.Thermal,
                )
            ) {
                appliedProfile = decision.effective
                engine.applyUpscale(decision.effective)
            }
        }
    }

    private fun resolveUserProfile(selection: Selection, detection: ContentDetection): UpscaleProfile {
        if (selection.bypass) return BuiltInPresets.OFF
        selection.live?.let { return it.toProfile() }
        return when (val selectedId = selection.presetId) {
            AUTO_PRESET_ID -> BuiltInPresets.forContentClass(detection.contentClass)
            else -> BuiltInPresets.byId(selectedId) ?: userPresets.byId(selectedId) ?: BuiltInPresets.OFF
        }
    }

    /** A file-pinned preset takes priority over the global default; a broken pin is cleared. */
    private fun initialPresetId(): String {
        val pinned = pinnedPresets.presetIdFor(media.uri) ?: return settings.presetId.value
        if (isKnownPreset(pinned)) return pinned
        pinnedPresets.unpin(media.uri)
        return settings.presetId.value
    }

    private fun isKnownPreset(id: String): Boolean =
        id == AUTO_PRESET_ID || BuiltInPresets.byId(id) != null || userPresets.byId(id) != null

    fun applyPreset(id: String) {
        if (!isKnownPreset(id)) return
        // Choosing a preset ends the live-shader experiment.
        liveShader.value = null
        if (isPinned.value) pinnedPresets.pin(media.uri, id) else settings.setPresetId(id)
        selectedPresetId.value = id
    }

    /**
     * Applies a single shader right away, without saving a preset. Null returns
     * control to the selected preset. Values start at the shader's defaults;
     * [setShaderParam] moves them while playing.
     */
    fun applyShader(fileName: String?) {
        liveShader.value = fileName?.let { LiveShader(it) }
    }

    /** Live `//!PARAM` change; null restores that param's default. */
    fun setShaderParam(name: String, value: Float?) {
        liveShader.update { current ->
            if (current == null) {
                null
            } else {
                val params = if (value == null) current.params - name else current.params + (name to value)
                current.copy(params = params)
            }
        }
    }

    /** Unpinning does not touch the current choice — the global default returns on next open. */
    fun togglePinned() {
        if (isPinned.value) {
            pinnedPresets.unpin(media.uri)
        } else {
            pinnedPresets.pin(media.uri, selectedPresetId.value)
        }
    }

    /**
     * Entering/leaving PiP or rotating the player viewport: the Media3 videoEffects
     * GL pipeline is bound to the surface size at prepare time; after a window resize
     * the frame is drawn with the old geometry — so we restart the chain.
     */
    fun onPipModeChanged() {
        refreshMedia3OutputGeometry()
    }

    fun onViewportSizeChanged(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (width == viewportWidth && height == viewportHeight) return

        val hadViewport = viewportWidth > 0 && viewportHeight > 0
        viewportWidth = width
        viewportHeight = height

        if (hadViewport) {
            refreshMedia3OutputGeometry()
        }
    }

    private fun refreshMedia3OutputGeometry() {
        if (engineType == EngineType.MEDIA3) {
            engine.applyUpscale(appliedProfile)
        }
    }

    /** Session-local bypass; adaptive/profile updates cannot turn processing back on. */
    fun disableProcessing() {
        processingDisabled.value = true
        adaptiveController.reset()
        healthTracker.reset()
        appliedProfile = BuiltInPresets.OFF
        engine.applyUpscale(BuiltInPresets.OFF)
    }

    companion object {
        const val AUTO_PRESET_ID = "auto"

        /** A pseudo-preset: the real chain is chosen by content class (core-detect). */
        val AUTO_PRESET = UpscaleProfile(
            id = AUTO_PRESET_ID,
            name = "Auto",
            description = "The preset is chosen by content class",
            builtIn = true,
        )
    }
}

/** A snapshot of the adaptive loop's inputs — to combine with the adaptiveEnabled toggle. */
private data class AdaptiveInputs(
    val user: UpscaleProfile,
    val device: DeviceStatus,
    val health: PlaybackHealth,
)

/**
 * A shader applied straight from the player: one-file chain plus the
 * `//!PARAM` values being tuned. It never reaches the preset store — closing
 * the player forgets it.
 */
internal data class LiveShader(
    val fileName: String,
    val params: Map<String, Float> = emptyMap(),
) {
    fun toProfile(): UpscaleProfile = UpscaleProfile(
        id = "live-$fileName",
        name = BundledShaders.byFileName(fileName)?.displayName ?: fileName,
        shaderChain = listOf(fileName),
        shaderParams = if (params.isEmpty()) emptyMap() else mapOf(fileName to params),
    )
}

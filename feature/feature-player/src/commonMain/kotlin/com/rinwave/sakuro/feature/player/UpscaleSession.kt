package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.adaptive.AdaptiveUpscaler
import com.rinwave.sakuro.core.adaptive.DeviceStatusMonitor
import com.rinwave.sakuro.core.adaptive.UpscaleStatus
import com.rinwave.sakuro.core.detect.ClassificationRequest
import com.rinwave.sakuro.core.detect.ContentClassifier
import com.rinwave.sakuro.core.detect.ContentDetection
import com.rinwave.sakuro.core.model.ContentClass
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.core.upscale.BundledShaders
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.UserShaderStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
    private val settings: SakuroSettings,
    presetStores: PresetStores,
    userShaderStore: UserShaderStore,
    private val contentClassifier: ContentClassifier,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val scope: CoroutineScope,
    private val folder: FolderMemory,
    /** Looking into the video for the sake of an offer is fine: it does not load the network a second time. */
    private val mayOfferAuto: Boolean,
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
    private data class Selection(val presetId: String, val live: LiveShader?, val bypass: Boolean = false) {
        /** The chain depends on the detected content class. */
        val followsContent: Boolean get() = presetId == AUTO_PRESET_ID && live == null && !bypass
    }

    private val selection = combine(selectedPresetId, liveShader, processingDisabled) { id, live, bypass ->
        Selection(id, live, bypass)
    }

    private val mayOffer = combine(selection, settings.mayOfferAutoPreset) { current, notOffered ->
        mayOfferAuto && notOffered && current == Selection(BuiltInPresets.OFF.id, live = null)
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

    /** The user picked a preset in this video, so a folder found later must not replace it. */
    private var presetChosen = false

    val detection: StateFlow<ContentDetection>
        field = MutableStateFlow(ContentDetection.UNKNOWN)
    private val detectionFinished = MutableStateFlow(false)

    /** This is anime and the user has never tried a preset: the screen suggests Auto, once ever. */
    val offersAuto: StateFlow<Boolean>
        field = MutableStateFlow(false)

    private val userProfile = combine(selection, detection, userPresets.presets) { current, detection, _ ->
        resolveUserProfile(current, detection)
    }

    private val adaptive =
        AdaptiveUpscaler(resolveUserProfile(Selection(selectedPresetId.value, null), detection.value))

    /** The chosen, the recommended and the applied profile. */
    val status: StateFlow<UpscaleStatus> = adaptive.status

    init {
        engine.setUpscaleDisplayLimit(settings.upscaleDisplayLimit.value)
        engine.applyUpscale(adaptive.applied)
    }

    fun start() {
        scope.launch { settings.upscaleDisplayLimit.collect { engine.setUpscaleDisplayLimit(it) } }
        scope.launch {
            // The first frame may have been set up before the folder was known.
            folder.remembered.filterNotNull().collect {
                if (!presetChosen) selectedPresetId.value = initialPresetId()
            }
        }
        scope.launch { detectWhenNeeded() }
        scope.launch { offerAutoForAnime() }
        scope.launch {
            adaptive.run(
                requested = userProfile,
                stats = engine.debugStats,
                device = deviceStatusMonitor.status,
                enabled = settings.adaptiveEnabled,
                isLive = { engine.state.value.isLive },
                applyProfile = engine::applyUpscale,
            )
        }
    }

    /**
     * Detection opens the file a second time and decodes frames, so it runs only while someone
     * reads the result: "Auto" choosing the chain, the debug overlay, or the offer of "Auto" that
     * has not been made yet. A finished one is kept.
     */
    private suspend fun detectWhenNeeded() {
        combine(selection, settings.debugOverlay, mayOffer) { current, overlay, offer ->
            overlay || offer || current.followsContent
        }
            .distinctUntilChanged()
            .collectLatest { needed ->
                if (!needed || detectionFinished.value) return@collectLatest
                contentClassifier.classify(ClassificationRequest(uri = media.uri, title = media.title))
                    .collect { detection.value = it }
                detectionFinished.value = true
            }
    }

    /** Waits for the final answer: the file name alone is wrong more often than the frames. */
    private suspend fun offerAutoForAnime() {
        combine(mayOffer, detectionFinished) { offer, finished ->
            offer && finished && detection.value.contentClass == ContentClass.ANIME
        }.first { it }
        offersAuto.value = true
    }

    /** From now on no other video offers it; this one stays until the user answers or it times out. */
    fun onAutoOfferShown() = settings.markAutoPresetOffered()

    fun closeAutoOffer() {
        offersAuto.value = false
    }

    /** No picture is shown: frame statistics mean nothing and the chain is left alone. */
    fun onHidden() = adaptive.onHidden()

    fun onShown() = adaptive.onShown()

    private fun resolveUserProfile(selection: Selection, detection: ContentDetection): UpscaleProfile {
        if (selection.bypass) return BuiltInPresets.OFF
        selection.live?.let { return it.toProfile() }
        return when (val selectedId = selection.presetId) {
            AUTO_PRESET_ID -> BuiltInPresets.forContentClass(detection.contentClass)
            else -> BuiltInPresets.byId(selectedId) ?: userPresets.byId(selectedId) ?: BuiltInPresets.OFF
        }
    }

    /** The file's pin first (a broken one is cleared), then the folder's last choice, then the default. */
    private fun initialPresetId(): String {
        val pinned = pinnedPresets.presetIdFor(media.uri)
        if (pinned != null) {
            if (isKnownPreset(pinned)) return pinned
            pinnedPresets.unpin(media.uri)
        }
        return folder.remembered.value?.presetId?.takeIf(::isKnownPreset) ?: settings.presetId.value
    }

    private fun isKnownPreset(id: String): Boolean =
        id == AUTO_PRESET_ID || BuiltInPresets.byId(id) != null || userPresets.byId(id) != null

    fun applyPreset(id: String) {
        if (!isKnownPreset(id)) return
        // Choosing a preset ends the live-shader experiment.
        liveShader.value = null
        presetChosen = true
        closeAutoOffer()
        if (isPinned.value) {
            pinnedPresets.pin(media.uri, id)
        } else {
            // Also the default for the folders without a choice of their own.
            settings.setPresetId(id)
            folder.update { it.copy(presetId = id) }
        }
        selectedPresetId.value = id
    }

    /**
     * Applies a single shader right away, without saving a preset. Null returns
     * control to the selected preset. Values start at the shader's defaults;
     * [setShaderParam] moves them while playing.
     */
    fun applyShader(fileName: String?) {
        liveShader.value = fileName?.let { LiveShader(it) }
        closeAutoOffer()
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

    /** Shows the original left of [split] (0..1 of the width); 0 turns the comparison off. */
    fun setCompareSplit(split: Float) = engine.setUpscaleCompare(split)

    /** Session-local bypass; adaptive/profile updates cannot turn processing back on. */
    fun disableProcessing() {
        processingDisabled.value = true
        closeAutoOffer()
        adaptive.reset(BuiltInPresets.OFF)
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

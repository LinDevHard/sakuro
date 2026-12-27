package com.rinwave.sakuro.engine.media3

import android.content.Context
import androidx.media3.common.Effect
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import com.rinwave.media3.usershader.ShaderDocument
import com.rinwave.media3.usershader.UserShaderGlEffect
import com.rinwave.sakuro.core.model.UpscalePass
import com.rinwave.sakuro.core.model.UpscaleProfile
import com.rinwave.sakuro.core.upscale.BundledShaderRole
import com.rinwave.sakuro.core.upscale.ParametricChain
import com.rinwave.sakuro.engine.media3.anime4k.Anime4KChain
import kotlin.math.roundToInt

/**
 * Builds a `GlEffect` chain from the abstract [UpscaleProfile] (docs/architecture.md §4):
 * - an explicit [UpscaleProfile.shaderChain] → one [UserShaderGlEffect] with the
 *   merged custom chain;
 * - anime/cartoon → a single [UserShaderGlEffect] with the canonical multi-pass
 *   Anime4K CNN chain followed by presentation at the requested size;
 * - otherwise the passes map through [ParametricChain] onto bundled shaders
 *   (denoise → Sakuro bilateral, upscale → ravu-r3 ×2, sharpen → CAS), one
 *   effect per pass so the canonical order survives and a broken pass degrades
 *   alone; strengths feed the shaders' `//!PARAM`s. A [Presentation] trims the
 *   result to the capped Upscale target, including runtime shader fallback.
 */
@UnstableApi
object UpscaleEffectChain {

    const val MAX_TARGET_HEIGHT = 2160

    internal data class BuiltChain(
        val effects: List<Effect>,
        val telemetry: EffectChainTelemetry,
        val sourceDependent: Boolean = false,
        val liveParams: LiveShaderParams = LiveShaderParams(),
    )

    /**
     * [chainTargetSize] is the real screen size handed to an explicit shader
     * chain as its `OUTPUT`; null keeps the library's open-gate fallback.
     */
    internal fun build(
        context: Context,
        profile: UpscaleProfile,
        sourceHeight: Int,
        chainTargetSize: Size? = null,
    ): BuiltChain {
        val custom = UserShaderChain.load(context, profile)
        val anime = if (custom?.document?.isEmpty == false) {
            ShaderDocument.EMPTY
        } else {
            Anime4KChain.load(context, profile)
        }
        return build(profile, sourceHeight, custom, anime, chainTargetSize) {
            UserShaderChain.loadByName(context, it)
        }
    }

    /** Assembles already loaded documents; file I/O stays outside chain construction. */
    @Suppress("LongParameterList")
    internal fun build(
        profile: UpscaleProfile,
        sourceHeight: Int,
        custom: UserShaderChain.Loaded?,
        anime: ShaderDocument,
        chainTargetSize: Size? = null,
        loadShader: (String) -> ShaderDocument?,
    ): BuiltChain {
        val telemetry = EffectChainTelemetry()
        if (custom != null && !custom.document.isEmpty) {
            val label = profile.shaderChain.joinToString(" → ")
            val effect = UserShaderGlEffect(
                custom.document,
                custom.values(profile),
                targetSize = chainTargetSize,
                onConfigured = telemetry.addShader(label),
            )
            return BuiltChain(
                listOf(effect),
                telemetry,
                sourceDependent = chainTargetSize != null,
                liveParams = LiveShaderParams(listOf(LiveShaderParams.Shader(effect, custom::values))) {
                    // The passes still matter: the screen limit reads them.
                    listOf(it.shaderChain, it.passes, custom.pinned(it))
                },
            )
        }
        if (!anime.isEmpty) {
            val effects = buildList {
                add(UserShaderGlEffect(anime, onConfigured = telemetry.addShader("Anime4K")))
                addPresentation(profile, sourceHeight, telemetry)
            }
            return BuiltChain(effects, telemetry, profile.passes.any { it is UpscalePass.Upscale })
        }
        val live = mutableListOf<LiveShaderParams.Shader>()
        return BuiltChain(
            buildParametricChain(profile, sourceHeight, telemetry, live, loadShader), telemetry,
            ParametricChain.forProfile(profile).any { it.shader.role == BundledShaderRole.UPSCALE },
            LiveShaderParams(live, ::parametricStructure),
        )
    }

    /** Everything but the strengths, which are the live values of a parametric chain. */
    private fun parametricStructure(profile: UpscaleProfile): Any = listOf(
        profile.contentClass,
        profile.shaderChain,
        ParametricChain.forProfile(profile).map { it.shader.id },
        profile.passes.filterIsInstance<UpscalePass.Upscale>(),
    )

    private fun buildParametricChain(
        profile: UpscaleProfile,
        sourceHeight: Int,
        telemetry: EffectChainTelemetry,
        live: MutableList<LiveShaderParams.Shader>,
        loadShader: (String) -> ShaderDocument?,
    ): List<Effect> = buildList {
        ParametricChain.forProfile(profile).forEach { link ->
            val document = loadShader(link.shader.fileName)
            val loaded = document != null && !document.isEmpty
            if (loaded) {
                val onConfigured = telemetry.addShader(link.shader.displayName)
                val effect = UserShaderGlEffect(document, link.params, onConfigured = onConfigured)
                add(effect)
                live += LiveShaderParams.Shader(effect) { next ->
                    ParametricChain.forProfile(next).firstOrNull { it.shader == link.shader }?.params.orEmpty()
                }
            }
            if (link.shader.role == BundledShaderRole.UPSCALE) {
                addPresentation(profile, sourceHeight, telemetry)
            }
        }
    }

    private fun MutableList<Effect>.addPresentation(
        profile: UpscaleProfile,
        sourceHeight: Int,
        telemetry: EffectChainTelemetry,
    ) {
        if (sourceHeight <= 0 || profile.passes.none { it is UpscalePass.Upscale }) return
        val target = targetHeight(profile, sourceHeight)
        // Always normalize: a successfully loaded shader may still fail on the GL thread.
        add(Presentation.createForHeight(target))
        telemetry.addPresentation(target)
    }

    /** Target frame height after the chain — for the debug overlay. */
    fun targetHeight(profile: UpscaleProfile, sourceHeight: Int): Int {
        val factor = profile.passes.filterIsInstance<UpscalePass.Upscale>().firstOrNull()?.factor ?: return sourceHeight
        return (sourceHeight * factor).roundToInt().coerceIn(1, MAX_TARGET_HEIGHT)
    }
}

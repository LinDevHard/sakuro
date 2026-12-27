package com.rinwave.sakuro.engine.media3

import androidx.media3.common.util.UnstableApi
import com.rinwave.media3.usershader.UserShaderGlEffect
import com.rinwave.sakuro.core.model.UpscaleProfile

/**
 * Moves the `//!TYPE DYNAMIC` params of a built chain to the values of another profile, without
 * replacing its effects: Media3 applies a new effect list only on prepare, which interrupts playback.
 *
 * [structure] is everything about a profile that is built into the effects. Two profiles with
 * equal structures differ only in the values the [shaders] read.
 */
@UnstableApi
internal class LiveShaderParams(
    private val shaders: List<Shader> = emptyList(),
    private val structure: (UpscaleProfile) -> Any = { it },
) {
    /** [valuesOf] gives the value of every param of [effect] under a profile, defaults included. */
    class Shader(val effect: UserShaderGlEffect, val valuesOf: (UpscaleProfile) -> Map<String, Float>)

    /**
     * Returns true when the effects now show [next]. False, having changed nothing, when only a
     * rebuild gets there, and for the same profile again: that is a request to rebuild.
     */
    fun update(current: UpscaleProfile, next: UpscaleProfile): Boolean {
        if (current == next || structure(current) != structure(next)) return false
        val changes = shaders.map { shader ->
            val old = shader.valuesOf(current)
            shader.valuesOf(next).filter { (name, value) -> old[name] != value }
        }
        val live = shaders.zip(changes).all { (shader, changed) ->
            shader.effect.parameters.names.containsAll(changed.keys)
        }
        if (!live) return false
        shaders.zip(changes).forEach { (shader, changed) -> shader.effect.parameters.update(changed) }
        return true
    }
}

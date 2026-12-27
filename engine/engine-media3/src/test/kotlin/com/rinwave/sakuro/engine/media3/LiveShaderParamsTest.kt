package com.rinwave.sakuro.engine.media3

import com.rinwave.media3.usershader.ShaderDocument
import com.rinwave.media3.usershader.UserShaderParser
import com.rinwave.sakuro.core.model.UpscalePass
import com.rinwave.sakuro.core.model.UpscaleProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveShaderParamsTest {

    @Test
    fun `a dynamic param of an explicit chain changes in place`() {
        val chain = explicit("a" to shader("DYNAMIC float", "strength"))
        val start = chain.profile()

        assertTrue(chain.update(start, chain.profile("a" to mapOf("strength" to 0.7f))))
        assertEquals(mapOf("strength" to 0.7f), chain.values(chain.profile("a" to mapOf("strength" to 0.7f))))
    }

    @Test
    fun `dropping an override returns to the default`() {
        val chain = explicit("a" to shader("DYNAMIC float", "strength"))

        assertTrue(chain.update(chain.profile("a" to mapOf("strength" to 0.7f)), chain.profile()))
        assertEquals(mapOf("strength" to 0.25f), chain.values(chain.profile()))
    }

    @Test
    fun `an override equal to the default needs no rebuild`() {
        val chain = explicit("a" to shader("float", "strength"))

        assertTrue(chain.update(chain.profile(), chain.profile("a" to mapOf("strength" to 0.25f))))
    }

    @Test
    fun `a static param needs a rebuild`() {
        val chain = explicit("a" to shader("float", "strength"))

        assertFalse(chain.update(chain.profile(), chain.profile("a" to mapOf("strength" to 0.7f))))
    }

    @Test
    fun `a name declared by two files stays pinned per file`() {
        val chain = explicit("a" to shader("DYNAMIC float", "strength"), "b" to shader("DYNAMIC float", "strength"))

        assertFalse(chain.update(chain.profile(), chain.profile("a" to mapOf("strength" to 0.7f))))
    }

    @Test
    fun `the same file twice in a chain is still live`() {
        val source = shader("DYNAMIC float", "strength")
        val chain = explicit("a" to source, "a" to source)

        assertTrue(chain.update(chain.profile(), chain.profile("a" to mapOf("strength" to 0.7f))))
    }

    @Test
    fun `applying the same profile again asks for a rebuild`() {
        val chain = explicit("a" to shader("DYNAMIC float", "strength"))

        assertFalse(chain.update(chain.profile(), chain.profile()))
    }

    @Test
    fun `parametric strengths change in place but other passes do not`() {
        val start = passes(UpscalePass.Denoise(0.2f), UpscalePass.Sharpen(0.3f))
        val built = UpscaleEffectChain.build(start, 1080, null, ShaderDocument.EMPTY) { file ->
            if (file == "CAS.glsl") shader("DYNAMIC float", "SHARPENING") else shader("DYNAMIC float", "intensity")
        }

        assertTrue(built.liveParams.update(start, passes(UpscalePass.Denoise(0.4f), UpscalePass.Sharpen(0.9f))))
        assertFalse(built.liveParams.update(start, passes(UpscalePass.Sharpen(0.3f))))
        assertFalse(built.liveParams.update(start, start.copy(passes = start.passes + UpscalePass.Upscale(2f))))
        assertFalse(built.liveParams.update(start, start.copy(shaderChain = listOf("a"))))
    }

    private class Explicit(private val files: List<String>, documents: List<ShaderDocument>) {
        private val loaded = UserShaderChain.merge(profile(), documents)
        private val built = UpscaleEffectChain.build(profile(), 1080, loaded, ShaderDocument.EMPTY) { null }

        fun profile(vararg params: Pair<String, Map<String, Float>>) =
            UpscaleProfile("test", "test", shaderChain = files, shaderParams = params.toMap())

        fun update(from: UpscaleProfile, to: UpscaleProfile) = built.liveParams.update(from, to)

        fun values(profile: UpscaleProfile) = loaded.values(profile)
    }

    private fun explicit(vararg files: Pair<String, ShaderDocument>) =
        Explicit(files.map { it.first }, files.map { it.second })

    private fun passes(vararg passes: UpscalePass) = UpscaleProfile("test", "test", passes = passes.toList())

    private fun shader(type: String, name: String) = UserShaderParser.parse(
        """
        //!PARAM $name
        //!TYPE $type
        //!MINIMUM 0
        //!MAXIMUM 1
        0.25
        //!HOOK MAIN
        //!BIND HOOKED
        vec4 hook() { return HOOKED_tex(HOOKED_pos) * $name; }
        """.trimIndent(),
    )
}

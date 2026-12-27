package com.rinwave.sakuro.engine.media3

import com.rinwave.media3.usershader.ShaderCheck
import com.rinwave.media3.usershader.UserShaderGlEffect
import com.rinwave.media3.usershader.UserShaderParser
import com.rinwave.media3.usershader.UserShaderValidator
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The shaders Sakuro ships must pass the validator of the pinned media3-usershader version. */
class BundledShaderAssetTest {

    private val shaders = listOf("anime4k", "shaders_bundled").flatMap { dir ->
        File("src/main/assets/$dir").listFiles().orEmpty().filter { it.extension in setOf("glsl", "hook") }
    }

    @Test
    fun `every shipped shader parses and plans`() {
        assertEquals(10, shaders.size)
        for (file in shaders) {
            assertEquals(ShaderCheck.Ok, UserShaderValidator.check(file.readText()), file.name)
        }
    }

    @Test
    fun `tunable parameters keep the names used by the parametric chain`() {
        fun param(name: String) = UserShaderParser.parse(File("src/main/assets/shaders_bundled/$name").readText())
            .params.single()
        assertEquals("SHARPENING", param("CAS.glsl").name)
        val denoise = param("Sakuro_Denoise_Bilateral.glsl")
        assertEquals("intensity", denoise.name)
        assertEquals(0f to 1f, denoise.minimum to denoise.maximum)
    }

    @Test
    fun `the strengths of the parametric chain change without a rebuild`() {
        for ((name, param) in listOf("CAS.glsl" to "SHARPENING", "Sakuro_Denoise_Bilateral.glsl" to "intensity")) {
            val document = UserShaderParser.parse(File("src/main/assets/shaders_bundled/$name").readText())
            assertEquals(setOf(param), UserShaderGlEffect(document).parameters.names, name)
        }
    }

    @Test
    fun `no shipped shader hides a directive marker inside a comment`() {
        // mpv scans for "//!" anywhere in a line, so a marker inside a comment
        // makes engine-mpv reject the whole shader at render time.
        for (file in shaders) {
            file.readLines().forEachIndexed { index, line ->
                assertTrue(line.indexOf("//!") <= 0, "${file.name}:${index + 1}: $line")
            }
        }
    }
}

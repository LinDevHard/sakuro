package com.rinwave.media3.usershader

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Keeps `oracle-cases.txt` and its fixtures in step without a device: every
 * case names a real shader the runtime accepts, every pixels case has its
 * libplacebo reference (run tools/shader-oracle/make-fixtures.sh after adding
 * one), and no reference is left over from a removed case.
 */
class OracleCasesTest {

    // Unit tests run with the module as the working directory.
    private val assets = File("src/androidTest/assets")
    private val cases = OracleCase.parse(File(assets, "oracle-cases.txt").readText())

    @Test
    fun `every case names a shader the runtime accepts`() {
        assertTrue(cases.isNotEmpty())
        for (case in cases) {
            val source = javaClass.getResourceAsStream("/usershader/${case.shader}")
                ?.bufferedReader()?.use { it.readText() }
                ?: error("${case.name}: no src/test/resources/usershader/${case.shader}")
            assertEquals(null, UserShaderValidator.validate(source), "${case.name}: ${case.shader}")
        }
    }

    @Test
    fun `every pixels case has its libplacebo reference`() {
        val missing = cases.filter { it.pixels && !File(assets, it.reference).exists() }.map { it.name }
        assertTrue(missing.isEmpty(), "no reference for $missing — run tools/shader-oracle/make-fixtures.sh")
        for (input in cases.map { it.inputPicture }.distinct()) {
            assertTrue(File(assets, input).exists(), "missing $input — run tools/shader-oracle/make-fixtures.sh")
        }
    }

    @Test
    fun `no reference is left over from a removed case`() {
        val wanted = cases.filter { it.pixels }.map { File(it.reference).name }.toSet()
        val stale = File(assets, "oracle").listFiles().orEmpty()
            .map { it.name }
            .filter { !it.startsWith("input-") && it !in wanted }
        assertTrue(stale.isEmpty(), "stale references $stale — run tools/shader-oracle/make-fixtures.sh")
    }

    @Test
    fun `options override the default tolerance`() {
        val case = OracleCase.parse("a  s.glsl  grey  2  yuv  pixels+geometry  max=24 mean=0.15 outliers=0.02")
            .single()
        assertEquals(24, case.max)
        assertEquals(0.15, case.mean)
        assertEquals(0.02, case.outliers)
        assertEquals(OracleCase.DEFAULT_SHIFT, case.shift)
        assertTrue(case.pixels && case.geometry)
    }

    @Test
    fun `comments and blank lines are skipped`() {
        val parsed = OracleCase.parse("# header\n\na s.glsl colour 1 rgb pixels  # trailing\n")
        assertEquals(listOf("a"), parsed.map { it.name })
    }

    @Test
    fun `bad lines are rejected with their line number`() {
        val bad = listOf(
            "a s.glsl colour 3 rgb pixels" to "scale",
            "a s.glsl sepia 1 rgb pixels" to "input",
            "a s.glsl colour 1 cmyk pixels" to "planes",
            "a s.glsl colour 1 rgb vibes" to "checks",
            "a s.glsl colour 2 rgb geometry" to "grey input at scale 2",
            "a s.glsl colour 1 rgb pixels max=lots" to "max",
            "a s.glsl colour 1 rgb pixels speed=2" to "unknown options",
            "a s.glsl colour 1 rgb" to "fields",
        )
        for ((line, reason) in bad) {
            val error = assertFailsWith<IllegalArgumentException>(line) { OracleCase.parse("# c\n$line") }
            assertTrue(error.message.orEmpty().startsWith("oracle-cases.txt:2:"), error.message)
            assertTrue(error.message.orEmpty().contains(reason), "${error.message} lacks '$reason'")
        }
    }

    @Test
    fun `duplicate names are rejected`() {
        assertFailsWith<IllegalArgumentException> {
            OracleCase.parse("a s.glsl colour 1 rgb pixels\na t.glsl colour 1 rgb pixels")
        }
    }
}

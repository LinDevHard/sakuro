package com.rinwave.media3.usershader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Holds the runtime to libplacebo — the renderer mpv itself runs user shaders
 * with. Each `oracle/<case>.png` is libplacebo's output for the same shader on
 * the same input (tools/shader-oracle/make-fixtures.sh regenerates them); our
 * graph must reproduce it pixel by pixel within a small tolerance. This catches
 * what the VMAF bench cannot: a pass off by half a texel, a wrong hook order, a
 * mis-sized intermediate, a LUT read the wrong way round.
 *
 * The LUMA cases run on a grey picture: libplacebo gets it as YCbCr planes with
 * exact Y and neutral chroma, so only the luma path is compared, not our
 * RGB→YCbCr→RGB round trip.
 *
 * The `//!OFFSET` doublers (ravu, nnedi3) have no libplacebo reference: given
 * planes, libplacebo leaves their output half a pixel off. For them the test
 * measures the geometry instead: the picture's vertical bar edges must land
 * where an ideal 2x upscale puts them.
 *
 * The cases come from `oracle-cases.txt` (one line per shader, see its
 * header); each runs as its own test, named after the case.
 */
@UnstableApi
@RunWith(Parameterized::class)
internal class UserShaderOracleTest(private val case: OracleCase) {

    private val assets = InstrumentationRegistry.getInstrumentation().context.assets

    private fun bitmap(path: String): Bitmap = assets.open(path).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
    } ?: error("cannot decode $path")

    private fun shader(name: String): ShaderDocument =
        MpvUserShaderParser.parse(assets.open("usershader/$name").bufferedReader().use { it.readText() })

    /** Runs [shader] on `oracle/input-[input].png` with the `OUTPUT` size [target]. */
    private fun run(shader: String, input: String, target: Size): Bitmap {
        UserShaderImageProcessor(shader(shader), targetSize = target).use { processor ->
            val result = processor.process(bitmap("oracle/input-$input.png"))
            assertNull(result.stats.degradedReason, "$shader fell back to a copy")
            assertEquals(target.width to target.height, result.bitmap.width to result.bitmap.height, shader)
            return result.bitmap
        }
    }

    @Test
    fun matchesLibplacebo() {
        assumeTrue("${case.name} has no libplacebo reference", case.pixels)
        val expected = bitmap(case.reference)
        val actual = run(case.shader, case.input, Size(expected.width, expected.height))
        val difference = compare(expected, actual)
        Log.i(TAG, "${case.name}: $difference")
        val passed = difference.max <= case.max &&
            difference.mean <= case.mean &&
            difference.outliers <= case.outliers
        if (!passed) saveForInspection(case.name, actual)
        assertTrue(
            passed,
            "${case.name} differs from libplacebo: $difference " +
                "(allowed max ${case.max}, mean ${case.mean}, outliers ${case.outliers})",
        )
    }

    /** The shader doubles the grey picture without moving it: bar edges within `shift` px of 2x their place. */
    @Test
    fun keepsGeometry() {
        assumeTrue("${case.name} has no geometry check", case.geometry)
        val input = bitmap(case.inputPicture)
        val actual = run(case.shader, case.input, Size(input.width * 2, input.height * 2))
        val shift = edgeShift(input, actual)
        Log.i(TAG, "${case.name}: bar edges shifted by ${"%+.3f".format(shift)} px")
        if (abs(shift) > case.shift) saveForInspection(case.name, actual)
        assertTrue(abs(shift) <= case.shift, "${case.name} moves the picture by $shift px (allowed ±${case.shift})")
    }

    private data class Difference(
        val max: Int,
        val mean: Double,
        val outliers: Double,
        val worstX: Int,
        val worstY: Int,
    ) {
        override fun toString() = "max $max at ($worstX, $worstY), mean ${"%.4f".format(mean)}, " +
            "outliers ${"%.4f".format(outliers * 100)}%"
    }

    private fun pixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }

    private fun compare(expected: Bitmap, actual: Bitmap): Difference {
        val a = pixels(expected)
        val b = pixels(actual)
        var max = 0
        var worst = 0
        var sum = 0L
        var outliers = 0
        for (i in a.indices) {
            val r = abs(Color.red(a[i]) - Color.red(b[i]))
            val g = abs(Color.green(a[i]) - Color.green(b[i]))
            val bl = abs(Color.blue(a[i]) - Color.blue(b[i]))
            val d = maxOf(r, g, bl)
            sum += r + g + bl
            if (d > OUTLIER_STEPS) outliers++
            if (d > max) {
                max = d
                worst = i
            }
        }
        return Difference(
            max = max,
            mean = sum.toDouble() / (a.size * CHANNELS),
            outliers = outliers.toDouble() / a.size,
            worstX = worst % expected.width,
            worstY = worst / expected.width,
        )
    }

    /**
     * Mean horizontal offset of the colour bars' edges in [output] (a 2x
     * upscale of [input]) from the ideal 2x position. Edges are clean steps in
     * an input row inside the bars; in the output each one is located on rows
     * of the same band where the profile crosses halfway between the plateaus,
     * pixel centres at x + 0.5.
     */
    private fun edgeShift(input: Bitmap, output: Bitmap): Float {
        fun grey(bitmap: Bitmap, x: Int, y: Int) = Color.red(bitmap.getPixel(x, y))
        val row = (input.height * BAR_ROW).toInt()
        val edges = (EDGE_FLAT until input.width - EDGE_FLAT).filter { x ->
            abs(grey(input, x, row) - grey(input, x - 1, row)) > EDGE_STEP &&
                abs(grey(input, x - 1, row) - grey(input, x - EDGE_FLAT, row)) < FLAT &&
                abs(grey(input, x, row) - grey(input, x + EDGE_FLAT - 1, row)) < FLAT
        }
        assertTrue(edges.size >= MIN_EDGES, "only ${edges.size} bar edges found in the input")
        val shifts = edges.flatMap { edge ->
            (2 * row - BAND until 2 * row + BAND).mapNotNull { y -> crossing(output, 2 * edge, y) }
        }
        return shifts.average().toFloat()
    }

    /** Offset from [ideal] of where row [y] of [output] crosses halfway between its plateaus, or null. */
    private fun crossing(output: Bitmap, ideal: Int, y: Int): Float? {
        fun grey(x: Int) = Color.red(output.getPixel(x, y)).toFloat()
        val middle = (grey(ideal - SEARCH - 1) + grey(ideal + SEARCH)) / 2
        val x = (ideal - SEARCH until ideal + SEARCH).firstOrNull { x ->
            grey(x) != grey(x + 1) && (grey(x) - middle) * (grey(x + 1) - middle) <= 0
        } ?: return null
        return x + 0.5f + (middle - grey(x)) / (grey(x + 1) - grey(x)) - ideal
    }

    /**
     * Keeps a failing case's output to diff against the reference. AGP's
     * connected tests pull `additionalTestOutputDir` into
     * `build/outputs/connected_android_test_additional_output/`.
     */
    private fun saveForInspection(name: String, actual: Bitmap) {
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?.let(::File)
            ?: InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("oracle")
            ?: return
        dir.mkdirs()
        val file = File(dir, "oracle-$name.png")
        file.outputStream().use { actual.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i(TAG, "$name: our output saved to ${file.absolutePath}")
    }

    companion object {
        /** Every line of `oracle-cases.txt`, one parameterized run each. */
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<OracleCase> = InstrumentationRegistry.getInstrumentation().context.assets
            .open("oracle-cases.txt").bufferedReader().use { OracleCase.parse(it.readText()) }

        private const val TAG = "UserShaderOracle"
        private const val CHANNELS = 3
        private const val OUTLIER_STEPS = 2

        /** A row of the input inside the colour bars, below the gradient band. */
        private const val BAR_ROW = 0.88f
        private const val EDGE_STEP = 20
        private const val EDGE_FLAT = 3
        private const val FLAT = 3
        private const val MIN_EDGES = 3

        /** Output rows measured around the bar row, and the search half-width around an edge. */
        private const val BAND = 8
        private const val SEARCH = 4
    }
}

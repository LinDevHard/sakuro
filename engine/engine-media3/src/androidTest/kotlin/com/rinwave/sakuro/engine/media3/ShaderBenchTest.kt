package com.rinwave.sakuro.engine.media3

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.Build
import android.os.SystemClock
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.test.platform.app.InstrumentationRegistry
import com.rinwave.media3.usershader.ShaderDocument
import com.rinwave.media3.usershader.ShaderGraphRuntimeStats
import com.rinwave.media3.usershader.UserShaderGlEffect
import com.rinwave.media3.usershader.UserShaderImageProcessor
import com.rinwave.media3.usershader.UserShaderParser
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Device half of `sakuro-bench shader-run`: renders and times shader chains
 * through the user-shader runtime the app ships. The host pushes `plan.json`,
 * the shaders and the frames to `/data/local/tmp`, starts one
 * test method at a time and pulls the results. Skipped unless the `shaderBench`
 * instrumentation argument is set, so ordinary connected runs ignore it.
 *
 * Measures the shader graph alone: no decoder, no display, no player.
 */
@UnstableApi
class ShaderBenchTest {

    private class Case(val name: String, val files: List<String>)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val arguments = InstrumentationRegistry.getArguments()
    private val root = File("/data/local/tmp/sakuro-shader-bench")
    private val results by lazy { checkNotNull(instrumentation.targetContext.getExternalFilesDir("bench")) }
    private val plan by lazy { JSONObject(File(root, "plan.json").readText()) }
    private val target by lazy { Size(plan.getInt("targetWidth"), plan.getInt("targetHeight")) }
    private val cases by lazy {
        plan.getJSONArray("cases").objects().map { case ->
            val files = case.getJSONArray("files")
            Case(case.getString("name"), List(files.length(), files::getString))
        }
    }

    @Before
    fun onlyOnRequest() = assumeTrue(arguments.getString("shaderBench") == "true")

    @After
    fun releaseCurrentContext() {
        EGL14.eglMakeCurrent(
            EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY),
            EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT,
        )
    }

    /** Renders every frame with the chain in the `case` argument to `out/<case>/<frame>.png`, at the target size. */
    @Test
    fun render() {
        val frames = checkNotNull(File(root, "frames").listFiles()).sortedBy { it.name }
        val writers = Executors.newFixedThreadPool(WRITERS)
        val slots = Semaphore(WRITERS * 2) // bounds the bitmaps waiting for PNG compression
        val case = cases.single { it.name == arguments.getString("case") }
        val directory = File(results, "out/${case.name}").apply { mkdirs() }
        var degraded: String? = null
        runCatching {
            UserShaderImageProcessor(load(case), targetSize = target).use { processor ->
                for (frame in frames) {
                    val result = processor.process(decode(frame))
                    degraded = result.stats.degradedReason
                    if (degraded == null && isUniform(result.bitmap)) degraded = "GPU context lost: blank output"
                    if (degraded != null) break
                    slots.acquire()
                    writers.execute {
                        try {
                            write(result.bitmap, File(directory, frame.name))
                        } finally {
                            slots.release()
                        }
                    }
                }
            }
        }.onFailure { degraded = it.toString() }
        File(results, "render.json").writeText(
            JSONObject().put("name", case.name).put("degraded", degraded ?: JSONObject.NULL).toString(),
        )
        writers.shutdown()
        check(writers.awaitTermination(2, TimeUnit.MINUTES)) { "PNG writers did not finish" }
    }

    /**
     * GPU cost at full load. Batches overlap, so the GPU never idles and the
     * governor has no reason to lower the clock; a sample is the time between
     * two batch completions. Warm-up lasts until the timings stop improving,
     * because after a pause some governors need seconds to reach full speed.
     * Every round visits the chains in a new random order.
     */
    @Test
    fun throughput() = measure("throughput") { draw, timerMs, result ->
        val warmupStart = SystemClock.elapsedRealtime()
        var best = Double.MAX_VALUE
        var improvedAt = warmupStart
        stream(draw, framesFor(WARMUP_BATCH_MS, finished(draw, 2))) { frameMs ->
            val now = SystemClock.elapsedRealtime()
            if (frameMs < best * SIGNIFICANT_GAIN) {
                best = frameMs
                improvedAt = now
            }
            now - improvedAt < STEADY_MS && now - warmupStart < WARMUP_LIMIT_MS
        }
        val count = framesFor(BATCH_MS, best)
        val samples = JSONArray()
        val timer = JSONArray() // independent cross-check of the wall-clock figure
        result.put("startMs", System.currentTimeMillis())
        val until = SystemClock.elapsedRealtime() + MEASURE_MS
        stream(draw, count) { frameMs ->
            samples.put(frameMs)
            timerMs()?.let(timer::put)
            SystemClock.elapsedRealtime() < until || samples.length() < MIN_BATCHES
        }
        result.put("endMs", System.currentTimeMillis()).put("framesPerBatch", count).put("msPerFrame", samples)
            .put("timerMs", timer).put("warmupMs", SystemClock.elapsedRealtime() - warmupStart)
    }

    /**
     * What playback sees: one frame per period, at whatever clock the governor
     * picks. A sample is the time from the frame's slot to the GPU finishing it;
     * a late frame delays the next one, as it would in a player.
     */
    @Test
    fun paced() = measure("paced") { draw, _, result ->
        val periodNs = (NANOS_PER_SECOND / plan.getDouble("fps")).toLong()
        val warmup = plan.getInt("pacedWarmupFrames")
        val samples = JSONArray()
        var slot = System.nanoTime()
        val giveUpAt = slot + PACED_LIMIT_NS // a chain that is hopelessly late needs no full run
        for (index in 0 until warmup + plan.getInt("pacedFrames")) {
            if (samples.length() >= MIN_BATCHES && slot > giveUpAt) break
            if (index <= warmup) result.put("startMs", System.currentTimeMillis())
            while (true) {
                val wait = slot - System.nanoTime()
                if (wait <= 0) break
                Thread.sleep(wait / NANOS_PER_MS, (wait % NANOS_PER_MS).toInt())
            }
            val start = System.nanoTime()
            draw()
            GLES30.glFinish()
            val end = System.nanoTime()
            if (index >= warmup || end > giveUpAt) samples.put((end - start) / NANOS_PER_MS.toDouble())
            slot = maxOf(slot + periodNs, end)
        }
        result.put("endMs", System.currentTimeMillis()).put("periodMs", periodNs / NANOS_PER_MS.toDouble())
            .put("msPerFrame", samples)
    }

    private fun measure(
        phase: String,
        body: (draw: () -> Unit, timerMs: () -> Double?, result: JSONObject) -> Unit,
    ) {
        val file = File(results, "$phase.jsonl").apply { delete() }
        file.appendText(device().toString() + "\n")
        val inputs = plan.getJSONArray("${phase}Inputs").objects()
        val random = Random(plan.getInt("seed"))
        val skip = mutableSetOf<String>()
        repeat(plan.getInt("${phase}Rounds")) { round ->
            val runs = inputs.flatMap { input -> cases.map { it to input } }.shuffled(random)
            for ((case, input) in runs) {
                val key = "${case.name}@${input.getString("file")}"
                if (key in skip) continue
                val result = JSONObject()
                    .put("name", case.name).put("input", input.getString("label")).put("round", round)
                runCatching { timed(case, File(root, input.getString("file")), result, body) }
                    .onFailure { result.put("error", it.toString()) }
                val slow = result.optDouble("firstFrameMs") > plan.getDouble("skipAfterMs")
                if (slow || result.has("error")) skip += key
                file.appendText(result.toString() + "\n")
            }
        }
    }

    private fun timed(
        case: Case,
        input: File,
        result: JSONObject,
        body: (() -> Unit, () -> Double?, JSONObject) -> Unit,
    ) = withContext {
        var stats: ShaderGraphRuntimeStats? = null
        val effect = UserShaderGlEffect(load(case), targetSize = target) { stats = it }
        effect.diagnostics.profilingEnabled = true
        val program = effect.toGlShaderProgram(instrumentation.targetContext, false) as BaseGlShaderProgram
        val textures = IntArray(2)
        val framebuffer = IntArray(1)
        try {
            val bitmap = decode(input)
            val configureStart = System.nanoTime()
            val size = program.configure(bitmap.width, bitmap.height)
            check(stats?.degradedReason == null) { "degraded: ${stats?.degradedReason}" }
            GLES30.glGenTextures(2, textures, 0)
            GLES30.glGenFramebuffers(1, framebuffer, 0)
            texture(textures[0]) { GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0) }
            texture(textures[1]) {
                GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, size.width, size.height)
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, textures[1], 0,
            )
            check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE)
            val draw = {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer[0])
                program.drawFrame(textures[0], 0L)
            }
            draw()
            GLES30.glFinish()
            // Compilation, allocation and the first frame: what a preset switch costs.
            val firstFrameMs = (System.nanoTime() - configureStart) / NANOS_PER_MS.toDouble()
            result.put("firstFrameMs", firstFrameMs)
                .put("passes", stats?.passes?.size ?: 0)
                .put("graphBytes", effect.diagnostics.plannedMemory?.totalBytes ?: 0L)
                .put("outputWidth", size.width).put("outputHeight", size.height)
            body(draw, { effect.diagnostics.gpuTimeNs?.let { it / NANOS_PER_MS.toDouble() } }, result)
            checkStillRendering(framebuffer[0], draw)
            val error = GLES30.glGetError()
            check(error == GLES30.GL_NO_ERROR) { "GL error $error" }
        } finally {
            GLES30.glDeleteFramebuffers(1, framebuffer, 0)
            GLES30.glDeleteTextures(2, textures, 0)
            program.release()
        }
    }

    /**
     * A driver that kills the context after a too long job turns every later
     * call into a no-op without a GL error, and no-ops look extremely fast.
     */
    private fun checkStillRendering(framebuffer: Int, draw: () -> Unit) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
        GLES30.glClearColor(1f, 0f, 1f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        draw()
        val pixels = ByteBuffer.allocateDirect(target.width * 4).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
        GLES30.glReadPixels(0, target.height / 2, target.width, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
        val values = pixels.asIntBuffer()
        val first = values.get(0)
        check((1 until target.width).any { values.get(it) != first }) {
            "GPU context lost: the driver stopped rendering"
        }
    }

    /**
     * Submits batches of [frames] with one always queued behind the running one
     * and reports each batch's time per frame until [onBatch] returns false.
     */
    private fun stream(draw: () -> Unit, frames: Int, onBatch: (Double) -> Boolean) {
        fun submit(): Long {
            repeat(frames) { draw() }
            return GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0).also { GLES30.glFlush() }
        }

        fun await(fence: Long): Long {
            val status = GLES30.glClientWaitSync(fence, GLES30.GL_SYNC_FLUSH_COMMANDS_BIT, FENCE_TIMEOUT_NS)
            GLES30.glDeleteSync(fence)
            check(status == GLES30.GL_ALREADY_SIGNALED || status == GLES30.GL_CONDITION_SATISFIED) {
                "GPU context lost: fence status $status"
            }
            return System.nanoTime()
        }

        var running = submit()
        var queued = submit()
        var last = await(running)
        do {
            running = queued
            queued = submit()
            val now = await(running)
            val frameMs = (now - last) / NANOS_PER_MS.toDouble() / frames
            last = now
        } while (onBatch(frameMs))
        await(queued)
    }

    private fun finished(draw: () -> Unit, frames: Int): Double {
        val start = System.nanoTime()
        repeat(frames) { draw() }
        GLES30.glFinish()
        return (System.nanoTime() - start) / NANOS_PER_MS.toDouble() / frames
    }

    private fun framesFor(durationMs: Double, frameMs: Double) =
        (durationMs / frameMs).toInt().coerceIn(1, MAX_BATCH)

    private fun texture(id: Int, upload: () -> Unit) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        upload()
    }

    private fun load(case: Case): ShaderDocument =
        ShaderDocument.merge(case.files.map { UserShaderParser.parse(File(root, "shaders/$it").readText()) })

    private fun decode(file: File): Bitmap = checkNotNull(
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inScaled = false }),
    ) { "cannot decode $file" }

    private fun isUniform(bitmap: Bitmap): Boolean {
        val row = IntArray(bitmap.width)
        bitmap.getPixels(row, 0, bitmap.width, 0, bitmap.height / 2, bitmap.width, 1)
        return row.all { it == row[0] }
    }

    /** The app presents a chain that overshoots the target with one bilinear step; so does this. */
    private fun write(bitmap: Bitmap, file: File) {
        val scaled = Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
        file.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
    }

    private fun device(): JSONObject = withContext {
        JSONObject().put("model", Build.MODEL).put("sdk", Build.VERSION.SDK_INT)
            .put("renderer", GLES30.glGetString(GLES30.GL_RENDERER)).put("gl", GLES30.glGetString(GLES30.GL_VERSION))
    }

    /** Runs [block] with a private ES 3 context current; everything renders into framebuffers. */
    private fun <T> withContext(block: () -> T): T {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0))
        val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
        val attributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, IntArray(1), 0))
        val context = EGL14.eglCreateContext(
            display, configs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        val surface = EGL14.eglCreatePbufferSurface(
            display, configs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        try {
            check(EGL14.eglMakeCurrent(display, surface, surface, context))
            return block()
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)

    private companion object {
        const val EGL_OPENGL_ES3_BIT = 0x40
        const val NANOS_PER_MS = 1_000_000L
        const val NANOS_PER_SECOND = 1e9
        const val WRITERS = 6
        const val WARMUP_LIMIT_MS = 5_000L
        const val WARMUP_BATCH_MS = 30.0
        const val STEADY_MS = 700L
        const val SIGNIFICANT_GAIN = 0.97
        const val FENCE_TIMEOUT_NS = 20_000_000_000L
        const val PACED_LIMIT_NS = 6_000_000_000L
        const val MEASURE_MS = 500L
        const val BATCH_MS = 50.0
        const val MIN_BATCHES = 3
        const val MAX_BATCH = 300
    }
}

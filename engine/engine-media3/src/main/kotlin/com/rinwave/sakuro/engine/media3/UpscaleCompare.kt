package com.rinwave.sakuro.engine.media3

import android.opengl.GLES20
import android.opengl.GLES30
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.PassthroughShaderProgram
import java.util.concurrent.Executor

/**
 * Live before/after comparison around the upscale chain.
 *
 * [captureEffect] goes first in the effect list and [mergeEffect] last. While [split] is 0 both
 * forward the frame texture untouched (no copy, no draw), so an idle compare costs nothing. With
 * a split, the capture stage keeps a copy of each source frame and the merge stage draws the part
 * of the frame left of [split] from that copy (bilinearly scaled to the output size, i.e. what a
 * player without processing would show) and the rest from the processed frame.
 *
 * [split] is written by the UI thread and read on the GL thread per frame, so moving the divider
 * needs no re-prepare.
 */
@UnstableApi
internal class UpscaleCompare {

    /** 0..1 of the frame width shown unprocessed, from the left; 0 is off, 1 is the whole frame. */
    @Volatile
    var split: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    /** The capture stage of the running pipeline; the merge stage reads originals from it. */
    @Volatile
    private var store: OriginalFrameStore? = null

    val captureEffect: GlEffect = GlEffect { _, useHdr -> CaptureProgram(useHdr) }

    val mergeEffect: GlEffect = GlEffect { _, useHdr -> MergeProgram(useHdr) }

    /**
     * Copies of recent source frames keyed by presentation time. Frames reach the merge stage a
     * few frames after capture (each stage in between holds one), so a short ring is enough; a
     * frame whose original has already been evicted is shown processed.
     */
    private class OriginalFrameStore(private val useHdr: Boolean) {
        private val frames = LinkedHashMap<Long, GlTextureInfo>()
        private val free = ArrayDeque<GlTextureInfo>()
        private var readFbo = C.INDEX_UNSET

        fun capture(input: GlTextureInfo, presentationTimeUs: Long) {
            val target = frames.remove(presentationTimeUs) ?: obtain(input.width, input.height)
            if (readFbo == C.INDEX_UNSET) {
                val ids = IntArray(1)
                GLES20.glGenFramebuffers(1, ids, 0)
                readFbo = ids[0]
            }
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, readFbo)
            GLES30.glFramebufferTexture2D(
                GLES30.GL_READ_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, input.texId, 0,
            )
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, target.fboId)
            GLES30.glBlitFramebuffer(
                0, 0, input.width, input.height,
                0, 0, target.width, target.height,
                GLES20.GL_COLOR_BUFFER_BIT, GLES20.GL_NEAREST,
            )
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GlUtil.checkGlError()
            frames[presentationTimeUs] = target
            while (frames.size > CAPACITY) {
                val oldest = frames.keys.first()
                frames.remove(oldest)?.let(free::addLast)
            }
        }

        fun find(presentationTimeUs: Long): GlTextureInfo? = frames[presentationTimeUs]

        fun clear() {
            free.addAll(frames.values)
            frames.clear()
        }

        fun release() {
            (frames.values + free).forEach { runCatching { it.release() } }
            frames.clear()
            free.clear()
            if (readFbo != C.INDEX_UNSET) runCatching { GlUtil.deleteFbo(readFbo) }
            readFbo = C.INDEX_UNSET
        }

        private fun obtain(width: Int, height: Int): GlTextureInfo {
            // A resolution change leaves stale-sized textures behind; drop them.
            while (free.isNotEmpty()) {
                val candidate = free.removeFirst()
                if (candidate.width == width && candidate.height == height) return candidate
                runCatching { candidate.release() }
            }
            val texId = GlUtil.createTexture(width, height, useHdr)
            return GlTextureInfo(texId, GlUtil.createFboForTexture(texId), C.INDEX_UNSET, width, height)
        }
    }

    /** First stage: forwards the source frame and, while comparing, keeps a copy of it. */
    private inner class CaptureProgram(useHdr: Boolean) : PassthroughShaderProgram() {
        private val frames = OriginalFrameStore(useHdr)

        init {
            store = frames
        }

        override fun queueInputFrame(
            glObjectsProvider: GlObjectsProvider,
            inputTexture: GlTextureInfo,
            presentationTimeUs: Long,
        ) {
            if (split > 0f) {
                try {
                    frames.capture(inputTexture, presentationTimeUs)
                } catch (e: GlUtil.GlException) {
                    Log.w(TAG, "original frame capture failed: ${e.message}")
                }
            } else {
                frames.clear()
            }
            super.queueInputFrame(glObjectsProvider, inputTexture, presentationTimeUs)
        }

        override fun flush() {
            frames.clear()
            super.flush()
        }

        override fun release() {
            super.release()
            if (store === frames) store = null
            frames.release()
        }
    }

    /**
     * Last stage, capacity one frame. Without a split (or without a captured original) the
     * processed texture is forwarded as is; otherwise both halves are drawn into an owned texture.
     */
    private inner class MergeProgram(private val useHdr: Boolean) : GlShaderProgram {
        private var inputListener: GlShaderProgram.InputListener = object : GlShaderProgram.InputListener {}
        private var outputListener: GlShaderProgram.OutputListener = object : GlShaderProgram.OutputListener {}
        private var errorListener: GlShaderProgram.ErrorListener = GlShaderProgram.ErrorListener { }
        private var errorExecutor: Executor = Executor { it.run() }

        private var program: GlProgram? = null
        private var output: GlTextureInfo? = null
        private var busy = false

        override fun setInputListener(inputListener: GlShaderProgram.InputListener) {
            this.inputListener = inputListener
            if (!busy) inputListener.onReadyToAcceptInputFrame()
        }

        override fun setOutputListener(outputListener: GlShaderProgram.OutputListener) {
            this.outputListener = outputListener
        }

        override fun setErrorListener(executor: Executor, errorListener: GlShaderProgram.ErrorListener) {
            errorExecutor = executor
            this.errorListener = errorListener
        }

        override fun queueInputFrame(
            glObjectsProvider: GlObjectsProvider,
            inputTexture: GlTextureInfo,
            presentationTimeUs: Long,
        ) {
            busy = true
            val currentSplit = split
            val original = if (currentSplit > 0f) store?.find(presentationTimeUs) else null
            if (original == null) {
                outputListener.onOutputFrameAvailable(inputTexture, presentationTimeUs)
                return
            }
            try {
                val target = outputFor(inputTexture)
                draw(inputTexture, original, target, currentSplit)
                inputListener.onInputFrameProcessed(inputTexture)
                outputListener.onOutputFrameAvailable(target, presentationTimeUs)
            } catch (e: GlUtil.GlException) {
                errorExecutor.execute {
                    errorListener.onError(VideoFrameProcessingException(e, presentationTimeUs))
                }
            }
        }

        override fun releaseOutputFrame(outputTexture: GlTextureInfo) {
            busy = false
            // An owned texture just returns to us; a forwarded one goes back upstream.
            if (outputTexture.texId != output?.texId) inputListener.onInputFrameProcessed(outputTexture)
            inputListener.onReadyToAcceptInputFrame()
        }

        override fun signalEndOfCurrentInputStream() {
            outputListener.onCurrentOutputStreamEnded()
        }

        override fun flush() {
            busy = false
            inputListener.onFlush()
            inputListener.onReadyToAcceptInputFrame()
        }

        override fun release() {
            try {
                program?.delete()
                output?.release()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e)
            }
            program = null
            output = null
        }

        private fun outputFor(input: GlTextureInfo): GlTextureInfo {
            output?.let { if (it.width == input.width && it.height == input.height) return it }
            output?.release()
            val texId = GlUtil.createTexture(input.width, input.height, useHdr)
            return GlTextureInfo(texId, GlUtil.createFboForTexture(texId), C.INDEX_UNSET, input.width, input.height)
                .also { output = it }
        }

        private fun draw(processed: GlTextureInfo, original: GlTextureInfo, target: GlTextureInfo, split: Float) {
            val glProgram = program ?: GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
                setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                )
            }.also { program = it }
            GlUtil.focusFramebufferUsingCurrentContext(target.fboId, target.width, target.height)
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uProcessed", processed.texId, 0)
            glProgram.setSamplerTexIdUniform("uOriginal", original.texId, 1)
            glProgram.setFloatUniform("uSplit", split)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        }
    }

    private companion object {
        const val TAG = "UpscaleCompare"
        const val CAPACITY = 6

        const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexCoords;
            void main() {
                gl_Position = aFramePosition;
                vTexCoords = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        // highp: mediump texture coordinates are off by pixels at 4K.
        const val FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform sampler2D uProcessed;
            uniform sampler2D uOriginal;
            uniform float uSplit;
            varying vec2 vTexCoords;
            void main() {
                gl_FragColor = vTexCoords.x < uSplit
                    ? texture2D(uOriginal, vTexCoords)
                    : texture2D(uProcessed, vTexCoords);
            }
        """
    }
}

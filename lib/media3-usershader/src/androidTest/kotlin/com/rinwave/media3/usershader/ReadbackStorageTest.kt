package com.rinwave.media3.usershader

import android.opengl.GLES30
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import kotlin.test.assertEquals

/**
 * Guards the readback target of [UserShaderImageProcessor] against the
 * emulator's gfxstream bug: a `glTexStorage2D` RGBA8 texture created after a
 * context freed `GL_FLOAT`-uploaded textures (a LUT) fails `glReadPixels` with
 * `GL_INVALID_OPERATION` in about 9 of 10 rounds. On a real driver this test
 * is trivially green.
 */
@RunWith(AndroidJUnit4::class)
internal class ReadbackStorageTest {

    @Test
    fun readbackSurvivesFreedFloatTextures() {
        val failures = (1..ROUNDS).count {
            freeFloatTextures()
            readBack() != GLES30.GL_NO_ERROR
        }
        assertEquals(0, failures, "glReadPixels failed in $failures of $ROUNDS rounds")
    }

    /** A context that uploads float data the way LUTs do, then tears it all down. */
    private fun freeFloatTextures() = withContext {
        val textures = IntArray(FLOAT_TEXTURES)
        GLES30.glGenTextures(textures.size, textures, 0)
        textures.forEach {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, it)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, SIZE, SIZE, 0, GLES30.GL_RGBA, GLES30.GL_FLOAT, null,
            )
        }
        GLES30.glDeleteTextures(textures.size, textures, 0)
    }

    /** A fresh context reads back a processor-style target; returns the GL error. */
    private fun readBack(): Int = withContext {
        val texture = IntArray(1)
        val fbo = IntArray(1)
        GLES30.glGenTextures(1, texture, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture[0])
        UserShaderImageProcessor.allocateReadbackStorage(SIZE, SIZE)
        GLES30.glGenFramebuffers(1, fbo, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture[0], 0,
        )
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glGetError()
        GLES30.glReadPixels(
            0, 0, SIZE, SIZE, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(SIZE * SIZE * 4),
        )
        GLES30.glGetError()
    }

    private fun <T> withContext(block: () -> T): T {
        val egl = checkNotNull(OffscreenEgl.create()) { "no ES 3 context" }
        try {
            check(egl.makeCurrent()) { "could not make the context current" }
            return block()
        } finally {
            egl.destroy()
        }
    }

    private companion object {
        const val ROUNDS = 50
        const val FLOAT_TEXTURES = 8
        const val SIZE = 64
    }
}

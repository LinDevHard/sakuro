package com.rinwave.sakuro.engine.media3

import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Surface
import android.view.SurfaceHolder

internal val FULL = Rect(0, 0, 1008, 567)
internal val PIP = Rect(0, 0, 562, 316)

/** A window surface without a window: only what ExoPlayer asks a holder for. */
internal class ResizableHolder(private val surface: Surface) : SurfaceHolder {
    private val callbacks = mutableListOf<SurfaceHolder.Callback>()
    private var frame = FULL

    fun resize(size: Rect) {
        frame = size
        callbacks.toList().forEach { it.surfaceChanged(this, PixelFormat.RGBA_8888, size.width(), size.height()) }
    }

    override fun addCallback(callback: SurfaceHolder.Callback) {
        callbacks += callback
    }

    override fun removeCallback(callback: SurfaceHolder.Callback) {
        callbacks -= callback
    }

    override fun getSurface() = surface
    override fun getSurfaceFrame() = frame
    override fun isCreating() = false

    @Deprecated("Deprecated in Java")
    override fun setType(type: Int) = Unit
    override fun setFixedSize(width: Int, height: Int) = Unit
    override fun setSizeFromLayout() = Unit
    override fun setFormat(format: Int) = Unit
    override fun setKeepScreenOn(screenOn: Boolean) = Unit
    override fun lockCanvas(): Canvas? = null
    override fun lockCanvas(dirty: Rect?): Canvas? = null
    override fun unlockCanvasAndPost(canvas: Canvas?) = Unit
}

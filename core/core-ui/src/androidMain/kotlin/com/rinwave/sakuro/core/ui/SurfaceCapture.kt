package com.rinwave.sakuro.core.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * Copies what the surface currently shows: for Media3 the output of the effect (upscale) chain,
 * for mpv its rendered frame. Null when the surface is gone or has no frame yet.
 */
suspend fun SurfaceView.captureFrame(): Bitmap? {
    val surface = holder.surface
    val hasSize = width > 0 && height > 0
    if (!hasSize || surface == null || !surface.isValid) return null
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { continuation ->
        runCatching {
            PixelCopy.request(this, bitmap, { result ->
                if (result == PixelCopy.SUCCESS) {
                    continuation.resume(bitmap)
                } else {
                    bitmap.recycle()
                    continuation.resume(null)
                }
            }, Handler(Looper.getMainLooper()))
        }.onFailure {
            bitmap.recycle()
            continuation.resume(null)
        }
    }
}

/** Sample only the video buffer. PixelCopy owns the destination until its callback, even on cancellation. */
suspend fun SurfaceView.sampleScenePixels(): IntArray? {
    if (!isShown || !hasWindowFocus()) return null
    if (width <= 0 || height <= 0) return null
    val surface = holder.surface?.takeIf { it.isValid } ?: return null
    return withContext(Dispatchers.IO) {
        val bitmap = Bitmap.createBitmap(SAMPLE_WIDTH, SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
        try {
            val status = suspendCoroutine { continuation ->
                PixelCopy.request(surface, bitmap, { continuation.resume(it) }, Handler(Looper.getMainLooper()))
            }
            if (status != PixelCopy.SUCCESS) return@withContext null
            IntArray(SAMPLE_WIDTH * SAMPLE_HEIGHT).also {
                bitmap.getPixels(it, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, SAMPLE_HEIGHT)
            }
        } catch (_: IllegalArgumentException) {
            // The surface can disappear between checking validity and requesting a copy.
            null
        } catch (_: SecurityException) {
            null
        } finally {
            bitmap.recycle()
        }
    }
}

private const val SAMPLE_WIDTH = 32
private const val SAMPLE_HEIGHT = 18

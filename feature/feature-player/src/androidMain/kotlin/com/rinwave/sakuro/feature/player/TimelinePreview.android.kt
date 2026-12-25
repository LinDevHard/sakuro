package com.rinwave.sakuro.feature.player

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.IOException

private const val FRAME_STEP_MS = 500L
private const val CACHE_LIMIT = 12

/** One decoder per drag, never a network fetch. Conflate input while a frame is decoding. */
@Composable
internal actual fun previewFrame(uri: String, positionMs: Long): ImageBitmap? {
    val context = LocalContext.current.applicationContext
    val target by rememberUpdatedState(positionMs / FRAME_STEP_MS)
    val frame by produceState<ImageBitmap?>(null, uri) {
        if (Build.VERSION.SDK_INT < 27) return@produceState
        delay(90)
        withContext(Dispatchers.IO) {
            val source = Uri.parse(uri)
            if (source.scheme !in listOf("file", "content", null)) return@withContext
            val decoder = MediaMetadataRetriever()
            try {
                if (source.scheme == null) decoder.setDataSource(uri) else decoder.setDataSource(context, source)
                val cache = linkedMapOf<Long, ImageBitmap>()
                snapshotFlow { target }.conflate().collect { bucket ->
                    val image = cache[bucket] ?: decoder.getScaledFrameAtTime(
                        bucket * FRAME_STEP_MS * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        336,
                        184,
                    )?.asImageBitmap()
                    if (image != null) {
                        cache[bucket] = image
                        if (cache.size > CACHE_LIMIT) cache.remove(cache.keys.first())
                    }
                    value = image
                    delay(90)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                // Native decoders may report an unsupported container as a generic RuntimeException.
                value = null
            } catch (_: IOException) {
                value = null
            } finally {
                runCatching { decoder.release() }
            }
        }
    }
    return frame
}

package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.UpscaleRuntimeState
import kotlin.math.min

/**
 * The resolution gain shown next to the preset in the player header, e.g. "480p→1440p".
 *
 * Null when the chain is not running (inactive, passthrough) or does not change the
 * resolution, so the header then shows the preset name alone. Lines are taken from the
 * shorter side, so portrait video reads the same way as landscape.
 */
internal fun upscaleGainLabel(stats: DebugStats): String? {
    if (stats.upscaleRuntimeState == UpscaleRuntimeState.INACTIVE ||
        stats.upscaleRuntimeState == UpscaleRuntimeState.PASSTHROUGH
    ) {
        return null
    }
    val source = stats.sourceResolution?.let(::linesOf) ?: return null
    val output = stats.outputResolution?.let(::linesOf) ?: return null
    if (output <= source) return null
    return "${source}p→${output}p"
}

private fun linesOf(resolution: String): Int? {
    val parts = resolution.trim().split('x', 'X', '×')
    if (parts.size != 2) return null
    val width = parts[0].trim().toIntOrNull() ?: return null
    val height = parts[1].trim().toIntOrNull() ?: return null
    return min(width, height).takeIf { it > 0 }
}

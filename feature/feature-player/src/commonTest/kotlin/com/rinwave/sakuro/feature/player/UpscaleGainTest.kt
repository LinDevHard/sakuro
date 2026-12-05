package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.player.DebugStats
import com.rinwave.sakuro.core.player.UpscaleRuntimeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UpscaleGainTest {

    private fun stats(
        source: String? = "854x480",
        output: String? = "2560x1440",
        state: UpscaleRuntimeState = UpscaleRuntimeState.APPLIED,
    ) = DebugStats(sourceResolution = source, outputResolution = output, upscaleRuntimeState = state)

    @Test
    fun `applied chain shows source and output lines`() {
        assertEquals("480p→1440p", upscaleGainLabel(stats()))
        assertEquals("480p→1440p", upscaleGainLabel(stats(state = UpscaleRuntimeState.DEGRADED)))
        // mpv reports no runtime state but still renders the chain.
        assertEquals("480p→1440p", upscaleGainLabel(stats(state = UpscaleRuntimeState.UNKNOWN)))
    }

    @Test
    fun `portrait video counts the shorter side`() {
        assertEquals("720p→2160p", upscaleGainLabel(stats(source = "720x1280", output = "2160x3840")))
    }

    @Test
    fun `no gain when the chain is off or keeps the size`() {
        assertNull(upscaleGainLabel(stats(state = UpscaleRuntimeState.PASSTHROUGH)))
        assertNull(upscaleGainLabel(stats(state = UpscaleRuntimeState.INACTIVE)))
        assertNull(upscaleGainLabel(stats(output = "854x480")))
        assertNull(upscaleGainLabel(stats(output = null)))
        assertNull(upscaleGainLabel(stats(source = "garbage")))
    }
}

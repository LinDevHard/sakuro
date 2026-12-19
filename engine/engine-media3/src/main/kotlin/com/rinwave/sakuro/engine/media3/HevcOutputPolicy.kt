package com.rinwave.sakuro.engine.media3

/**
 * Give startup and intermittent stalls one window of grace. Once a decoder
 * switches to GLES it stays there until the next decoder is created.
 */
internal class HevcOutputPolicy {
    private var samples = 0
    private var drops = 0
    private var previousSlow = false
    private var switched = false

    fun resetWindow() {
        samples = 0
        drops = 0
        previousSlow = false
    }

    fun record(dropped: Boolean): Boolean {
        if (switched) return false
        if (dropped) drops++
        if (++samples < WINDOW) return false
        val slow = drops >= WINDOW / 4
        switched = slow && previousSlow
        previousSlow = slow
        samples = 0
        drops = 0
        return switched
    }

    private companion object {
        const val WINDOW = 24
    }
}

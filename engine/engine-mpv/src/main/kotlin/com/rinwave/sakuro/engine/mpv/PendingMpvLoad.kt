package com.rinwave.sakuro.engine.mpv

/** mpv's `start` option for the next file; it stays set, so a start from zero has to reset it. */
internal fun mpvStart(positionMs: Long): String = if (positionMs > 0) "${positionMs / 1000.0}" else "none"

/** A request is just a URI until the surface is ready. No descriptor belongs to this queue. */
internal class PendingMpvLoad {
    private var uri: String? = null

    fun replace(uri: String) {
        this.uri = uri
    }

    fun take(): String? = uri.also { clear() }

    fun clear() {
        uri = null
    }
}

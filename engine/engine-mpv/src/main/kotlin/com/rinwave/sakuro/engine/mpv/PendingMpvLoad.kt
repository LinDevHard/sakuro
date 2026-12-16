package com.rinwave.sakuro.engine.mpv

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

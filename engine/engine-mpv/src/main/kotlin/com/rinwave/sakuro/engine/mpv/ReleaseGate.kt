package com.rinwave.sakuro.engine.mpv

import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * Keeps background reads away from a destroyed native player: [release] waits for the reads in
 * progress, and no read starts after it. Guard one native call per [read], so that the main thread
 * never waits for more than that call.
 */
internal class ReleaseGate {
    private val lock = ReentrantReadWriteLock()
    private var released = false

    val isReleased: Boolean get() = lock.read { released }

    /** Runs [block], or returns null once the player is released. */
    fun <T> read(block: () -> T): T? = lock.read { if (released) null else block() }

    /** Returns false if the player was already released. */
    fun release(): Boolean = lock.write {
        val first = !released
        released = true
        first
    }
}

package com.rinwave.sakuro.core.ui

/**
 * Who controls a piece of window state: system bars, brightness, the PiP request.
 *
 * When one player replaces another, both stay composed until the transition ends and the
 * leaving one is disposed last. The screen that entered last owns the state; the replaced one
 * must neither change nor reset it. Main thread only.
 */
class ScreenOwnership {

    private var owner: Any? = null

    /** Call once, when [screen] enters. */
    fun claim(screen: Any) {
        owner = screen
    }

    fun isHeldBy(screen: Any): Boolean = owner === screen

    /** Call when [screen] leaves; true means nobody took over and the state has to be reset. */
    fun release(screen: Any): Boolean {
        if (!isHeldBy(screen)) return false
        owner = null
        return true
    }
}

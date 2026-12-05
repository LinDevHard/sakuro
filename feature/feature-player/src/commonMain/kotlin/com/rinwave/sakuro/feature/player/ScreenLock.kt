package com.rinwave.sakuro.feature.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Locks the player against accidental touches: while locked, taps, swipes, pinch
 * and the system back gesture do nothing but bring up the unlock button.
 *
 * [State.hintKey] grows with every blocked input, so the UI can restart the
 * timer that keeps the unlock button on screen.
 */
internal class ScreenLock {

    data class State(val locked: Boolean = false, val hintKey: Int = 0)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val isLocked: Boolean get() = _state.value.locked

    fun lock() {
        // Locking shows the unlock button once, so the user sees how to get out.
        _state.update { if (it.locked) it else State(locked = true, hintKey = it.hintKey + 1) }
    }

    fun unlock() {
        _state.update { it.copy(locked = false) }
    }

    /** A blocked touch or back press: show the unlock button again. */
    fun onBlockedInput() {
        _state.update { if (it.locked) it.copy(hintKey = it.hintKey + 1) else it }
    }
}

/** Touch screens only: on desktop a mouse does not tap by accident. */
internal expect val screenLockSupported: Boolean

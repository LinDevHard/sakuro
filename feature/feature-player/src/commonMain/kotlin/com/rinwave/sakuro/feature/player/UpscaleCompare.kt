package com.rinwave.sakuro.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

private const val DEFAULT_COMPARE_SPLIT = 0.5f

/** Before/after: a draggable split, or the whole original while the button is held. */
@Stable
internal class UpscaleCompare(available: State<Boolean>, private val onStart: () -> Unit) {
    val available: Boolean by available
    private var splitMode by mutableStateOf(false)
    private var held by mutableStateOf(false)

    /** Where the original ends, as a fraction of the width. */
    var split by mutableStateOf(DEFAULT_COMPARE_SPLIT)

    val showsSplit: Boolean get() = splitMode && !held
    val showsOriginal: Boolean get() = held
    val isOn: Boolean get() = held || splitMode

    /** What the engine draws unprocessed, from the left edge. */
    val engineSplit: Float
        get() = when {
            !available -> 0f
            held -> 1f
            splitMode -> split
            else -> 0f
        }

    /** The button's state and callbacks; null while there is nothing to compare. */
    val control: CompareControl?
        get() = if (available) {
            CompareControl(
                splitActive = splitMode,
                onToggleSplit = ::toggleSplit,
                onHoldOriginal = { held = it },
                onShowOriginal = {
                    split = 1f
                    splitMode = true
                    onStart()
                },
            )
        } else {
            null
        }

    fun stop() {
        splitMode = false
        held = false
    }

    private fun toggleSplit() {
        // A comparison left at the whole original would look like nothing happened when it opens again.
        if (!splitMode && split == 1f) split = DEFAULT_COMPARE_SPLIT
        splitMode = !splitMode
        onStart()
    }
}

@Composable
internal fun rememberUpscaleCompare(
    component: PlayerComponent,
    available: Boolean,
    onStart: () -> Unit,
): UpscaleCompare {
    val currentAvailable = rememberUpdatedState(available)
    val compare = remember(component) { UpscaleCompare(currentAvailable, onStart) }
    LaunchedEffect(compare, available) {
        if (!available) compare.stop()
    }
    LaunchedEffect(compare.engineSplit) { component.engine.setUpscaleCompare(compare.engineSplit) }
    return compare
}

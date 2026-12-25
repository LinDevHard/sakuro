package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * The area beside a dialog or panel that closes it on a tap. Place it behind the content, not around it.
 * Screen readers do not see it (a clickable would be a nameless full-screen button there), so the
 * content needs its own close button.
 */
@Composable
fun SakuroDismissArea(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val dismiss by rememberUpdatedState(onDismiss)
    Box(modifier.pointerInput(Unit) { detectTapGestures { dismiss() } })
}

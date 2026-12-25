package com.rinwave.sakuro.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.delay

/**
 * Makes screen readers speak [message] when this notice appears and when the message changes. It
 * replaces the semantics of the content, so do not put it around buttons.
 *
 * TalkBack speaks a live region only when its text changes. A plain live region that appears with its
 * text already set stays silent, so the text follows shortly after.
 */
@Composable
fun Modifier.announced(message: String): Modifier {
    var spoken by remember { mutableStateOf("") }
    LaunchedEffect(message) {
        delay(ANNOUNCE_DELAY_MS)
        spoken = message
    }
    return clearAndSetSemantics {
        text = AnnotatedString(spoken)
        liveRegion = LiveRegionMode.Polite
    }
}

/** Compose reports semantics changes to Android at most every 100 ms. */
private const val ANNOUNCE_DELAY_MS = 300L

package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.feature.player.hud.HudShadowRoom
import com.rinwave.sakuro.feature.player.hud.HudSlot
import com.rinwave.sakuro.feature.player.hud.PlayerHud
import com.rinwave.sakuro.feature.player.hud.SeekHud
import com.rinwave.sakuro.feature.player.hud.SeekHudWidth

@Composable
internal expect fun previewFrame(uri: String, positionMs: Long): ImageBitmap?

/** The seek HUD above the thumb while the timeline is dragged; [positionMs] is null when it is not. */
@Composable
internal fun TimelinePreview(
    uri: String?,
    positionMs: Long?,
    originMs: Long,
    durationMs: Long,
    chapters: List<Chapter>,
) {
    // Hold the last position, so the card fades out where the finger left it.
    val anchor = remember { longArrayOf(0L) }
    if (positionMs != null) anchor[0] = positionMs
    BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp)) {
        val width = minOf(SeekHudWidth, maxWidth)
        val fraction = (anchor[0].toFloat() / durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
        val x = (maxWidth * fraction - width / 2).coerceIn(0.dp, maxWidth - width)
        Box(
            Modifier.absoluteOffset(x = x, y = HudShadowRoom - 42.dp).width(width)
                .wrapContentHeight(Alignment.Bottom, unbounded = true),
            contentAlignment = Alignment.BottomCenter,
        ) {
            HudSlot(
                state = positionMs?.let { PlayerHud.Seek(it, it - originMs) },
                contentAlignment = Alignment.BottomCenter,
            ) { SeekHud(it, uri, chapters) }
        }
    }
}

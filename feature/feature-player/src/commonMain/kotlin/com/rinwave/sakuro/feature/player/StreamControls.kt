package com.rinwave.sakuro.feature.player

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.VideoQuality
import com.rinwave.sakuro.core.player.VideoQualityLabels
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_live
import com.rinwave.sakuro.feature.player.resources.player_live_go
import org.jetbrains.compose.resources.stringResource

/** Within this distance of the live edge the badge reads as "live" (red, pulsing). */
private const val LIVE_EDGE_TOLERANCE_MS = 3_000L
private val LiveRed = Color(0xFFFF3B5C)

/**
 * "● LIVE" pill: red and pulsing at the live edge; muted with "−0:42" when behind, and then a
 * tap jumps back to the edge.
 */
@Composable
internal fun LiveBadge(behindMs: Long, onGoLive: () -> Unit, modifier: Modifier = Modifier) {
    val atEdge = behindMs <= LIVE_EDGE_TOLERANCE_MS
    val goLive = stringResource(Res.string.player_live_go)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = onGoLive,
            enabled = !atEdge,
            shape = RoundedCornerShape(50),
            color = if (atEdge) LiveRed.copy(alpha = 0.18f) else SakuroColors.Surface.copy(alpha = 0.7f),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (atEdge) LiveRed.copy(alpha = 0.7f) else SakuroColors.TextMuted.copy(alpha = 0.4f),
            ),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = SakuroSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiveDot(pulsing = atEdge)
                Text(
                    text = if (atEdge) stringResource(Res.string.player_live) else goLive,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    color = if (atEdge) SakuroColors.TextPrimary else SakuroColors.TextMuted,
                )
            }
        }
        if (!atEdge) {
            Text(
                text = "−" + formatTime(behindMs),
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                color = SakuroColors.TextPrimary,
            )
        }
    }
}

@Composable
private fun LiveDot(pulsing: Boolean) {
    val alpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "live")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 900), RepeatMode.Reverse),
            label = "liveDot",
        )
        value
    } else {
        1f
    }
    Box(
        Modifier
            .size(7.dp)
            .alpha(alpha)
            .background(if (pulsing) LiveRed else SakuroColors.TextMuted, CircleShape),
    )
}

internal fun qualityBadge(quality: VideoQuality): String? {
    val nominal = VideoQualityLabels.nominalHeight(quality.width, quality.height)
    return when {
        nominal >= UHD_HEIGHT -> "UHD"
        nominal >= FULL_HD_HEIGHT -> "HD"
        else -> null
    }
}

private const val UHD_HEIGHT = 2160
private const val FULL_HD_HEIGHT = 1080

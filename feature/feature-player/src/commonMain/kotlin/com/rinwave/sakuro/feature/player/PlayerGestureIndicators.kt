package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize
import com.composables.icons.lucide.Minimize
import com.composables.icons.lucide.PictureInPicture2
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Volume2
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.feature.player.gestures.ZoomController
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.gesture_pip_hint
import com.rinwave.sakuro.feature.player.resources.gesture_pip_release
import com.rinwave.sakuro.feature.player.resources.scale_fill_screen
import com.rinwave.sakuro.feature.player.resources.scale_fit_to_screen
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class LevelControl {
    BRIGHTNESS,
    VOLUME,
}

/** Gesture feedback currently shown over the player. */
internal sealed interface GestureIndicator {
    sealed interface Top : GestureIndicator

    data class Seek(val targetMs: Long, val deltaMs: Long) : Top
    data class Level(val control: LevelControl, val value: Float) : GestureIndicator

    /** Swipe down to PiP; [armed] — releasing now enters PiP. */
    data class Pip(val armed: Boolean) : Top
}

/** "x2.3" zoom multiplier with one decimal digit. */
internal fun formatZoom(factor: Float): String {
    val tenths = (factor * 10f).roundToInt()
    return "×${tenths / 10}.${tenths % 10}"
}

@Composable
internal fun TopGestureIndicatorBadge(indicator: GestureIndicator.Top, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SakuroColors.Background.copy(alpha = 0.75f),
        contentColor = SakuroColors.TextPrimary,
        modifier = modifier,
    ) {
        when (indicator) {
            is GestureIndicator.Seek -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text(formatTime(indicator.targetMs), fontFamily = FontFamily.Monospace, fontSize = 20.sp)
                Text(
                    text = (if (indicator.deltaMs >= 0) "+" else "−") + formatTime(abs(indicator.deltaMs)),
                    fontSize = 13.sp,
                    color = SakuroColors.AccentSakura,
                )
            }

            is GestureIndicator.Pip -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = Lucide.PictureInPicture2,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (indicator.armed) SakuroColors.AccentSakura else SakuroColors.TextPrimary,
                )
                Text(
                    text = stringResource(
                        if (indicator.armed) Res.string.gesture_pip_release else Res.string.gesture_pip_hint,
                    ),
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
internal fun ZoomBadge(zoom: ZoomController, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = zoom.visible,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
    ) {
        val scale = zoom.value.scale
        Surface(
            shape = CircleShape,
            color = SakuroColors.Background.copy(alpha = 0.82f),
            contentColor = SakuroColors.TextPrimary,
        ) {
            Row(
                Modifier.animateContentSize().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (scale == 1f) Lucide.Minimize else Lucide.Maximize,
                    null,
                    Modifier.size(18.dp),
                    tint = SakuroColors.AccentSakura,
                )
                Text(
                    when (scale) {
                        1f -> stringResource(Res.string.scale_fit_to_screen)
                        zoom.fill -> stringResource(Res.string.scale_fill_screen)
                        else -> formatZoom(scale)
                    },
                    fontSize = 14.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun LevelIndicatorRail(indicator: GestureIndicator.Level, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SakuroColors.Background.copy(alpha = 0.72f),
        contentColor = SakuroColors.TextPrimary,
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Icon(
                when (indicator.control) {
                    LevelControl.BRIGHTNESS -> Lucide.Sun
                    LevelControl.VOLUME -> Lucide.Volume2
                },
                null,
                Modifier.size(18.dp),
                tint = SakuroColors.AccentSakura,
            )
            Box(
                modifier = Modifier
                    .height(150.dp)
                    .width(8.dp)
                    .background(SakuroColors.Twilight.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(indicator.value)
                        .background(SakuroColors.AccentSakura, CircleShape),
                )
            }
            Text(
                text = "${(indicator.value * 100).toInt()}%",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            )
        }
    }
}

package com.rinwave.sakuro.feature.player.hud

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize
import com.composables.icons.lucide.Minimize
import com.composables.icons.lucide.PictureInPicture2
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.SunDim
import com.composables.icons.lucide.Volume1
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.ZoomIn
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.formatTime
import com.rinwave.sakuro.core.player.Chapter
import com.rinwave.sakuro.core.player.Chapters
import com.rinwave.sakuro.core.ui.formatMultiplier
import com.rinwave.sakuro.feature.player.displayTitle
import com.rinwave.sakuro.feature.player.gestures.MAX_ZOOM
import com.rinwave.sakuro.feature.player.gestures.ZoomController
import com.rinwave.sakuro.feature.player.previewFrame
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.gesture_pip_hint
import com.rinwave.sakuro.feature.player.resources.gesture_pip_release
import com.rinwave.sakuro.feature.player.resources.player_compare_original
import com.rinwave.sakuro.feature.player.resources.scale_fill_screen
import com.rinwave.sakuro.feature.player.resources.scale_fit_to_screen
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class LevelControl {
    BRIGHTNESS,
    VOLUME,
}

/** Everything the player can say about an action in progress. */
internal sealed interface PlayerHud {
    /** Shown at the top centre, one at a time. */
    sealed interface Top : PlayerHud

    /** A vertical capsule: brightness on the left, volume on the right. */
    data class Level(val control: LevelControl, val value: Float) : PlayerHud

    data class Seek(val targetMs: Long, val deltaMs: Long) : Top

    /** Swipe down to PiP; [armed]: releasing now enters PiP. */
    data class Pip(val armed: Boolean) : Top
    data class Speed(val multiplier: Float) : Top
    data class Zoom(val scale: Float, val fill: Float) : Top

    /** The whole unprocessed frame is shown while the compare button is held. */
    data object Original : Top
}

/** The top slot holds one HUD: the swipe in progress wins, a lingering zoom readout yields to all. */
internal fun topHud(
    gesture: PlayerHud?,
    original: Boolean,
    speed: Float?,
    zoom: PlayerHud.Zoom?,
): PlayerHud.Top? = gesture as? PlayerHud.Top
    ?: PlayerHud.Original.takeIf { original }
    ?: speed?.let(PlayerHud::Speed)
    ?: zoom

/** "1.25×" with a fixed number of decimals, so the pill keeps its width during a pinch. */
internal fun formatZoom(factor: Float): String {
    val hundredths = (factor.coerceIn(1f, MAX_ZOOM) * 100f).roundToInt()
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}×"
}

internal fun formatSeekDelta(deltaMs: Long): String = (if (deltaMs < 0) "−" else "+") + formatTime(abs(deltaMs))

/**
 * Hosts the action HUDs over the video. They never take touches.
 * [previewUri] is null when frames cannot be decoded locally (streams).
 */
@Composable
internal fun BoxScope.PlayerHudHost(
    gesture: PlayerHud?,
    original: Boolean,
    speed: Float?,
    zoom: ZoomController,
    belowNotice: Boolean,
    previewUri: String?,
    chapters: List<Chapter>,
) {
    val zoomHud = if (zoom.visible) PlayerHud.Zoom(zoom.value.scale, zoom.fill) else null
    HudSlot(
        state = topHud(gesture, original, speed, zoomHud),
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier.align(Alignment.TopCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = if (belowNotice) 112.dp else 52.dp),
    ) { hud ->
        when (hud) {
            is PlayerHud.Seek -> SeekHud(hud, previewUri, chapters)
            is PlayerHud.Pip -> PipHud(hud)
            is PlayerHud.Speed -> HudPill {
                HudChevrons()
                Text("${formatMultiplier(hud.multiplier)}×", maxLines = 1)
            }
            is PlayerHud.Zoom -> ZoomHud(hud)
            PlayerHud.Original -> HudPill {
                Text(stringResource(Res.string.player_compare_original), maxLines = 1)
            }
        }
    }
    val level = gesture as? PlayerHud.Level
    LevelControl.entries.forEach { control ->
        // Physical sides, as in the gesture itself: they do not flip in right-to-left layouts.
        val side = when (control) {
            LevelControl.BRIGHTNESS -> AbsoluteAlignment.CenterLeft
            LevelControl.VOLUME -> AbsoluteAlignment.CenterRight
        }
        HudSlot(
            state = level?.takeIf { it.control == control },
            contentAlignment = side,
            modifier = Modifier.align(side)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = SakuroSpacing.xs),
        ) { LevelHud(it) }
    }
}

@Composable
private fun LevelHud(hud: PlayerHud.Level) {
    val icon = when (hud.control) {
        LevelControl.BRIGHTNESS -> if (hud.value < 0.5f) Lucide.SunDim else Lucide.Sun
        LevelControl.VOLUME -> when {
            hud.value <= 0f -> Lucide.VolumeX
            hud.value < 0.5f -> Lucide.Volume1
            else -> Lucide.Volume2
        }
    }
    HudSurface {
        Column(
            Modifier.padding(horizontal = SakuroSpacing.xxs, vertical = SakuroSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
        ) {
            HudIcon(icon)
            Box(
                Modifier.height(132.dp).width(6.dp).clip(CircleShape)
                    .background(SakuroColors.TextPrimary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(hud.value.coerceIn(0f, 1f))
                        .background(SakuroColors.AccentSakura, CircleShape),
                )
            }
            // No percent sign: "100%" is wider than the capsule.
            Text("${(hud.value * 100).roundToInt()}", maxLines = 1)
        }
    }
}

@Composable
private fun ZoomHud(hud: PlayerHud.Zoom) {
    // The icon marks the snap points; screen readers get their names.
    val snap = when (hud.scale) {
        1f -> stringResource(Res.string.scale_fit_to_screen)
        hud.fill -> stringResource(Res.string.scale_fill_screen)
        else -> null
    }
    val icon = when (hud.scale) {
        1f -> Lucide.Minimize
        hud.fill -> Lucide.Maximize
        else -> Lucide.ZoomIn
    }
    HudPill(if (snap == null) Modifier else Modifier.semantics { contentDescription = snap }) {
        HudIcon(icon)
        Text(formatZoom(hud.scale), maxLines = 1)
    }
}

@Composable
private fun PipHud(hud: PlayerHud.Pip) {
    HudPill {
        HudIcon(
            Lucide.PictureInPicture2,
            tint = if (hud.armed) SakuroColors.AccentSakura else SakuroColors.TextPrimary,
        )
        Text(stringResource(if (hud.armed) Res.string.gesture_pip_release else Res.string.gesture_pip_hint))
    }
}

/** Seek preview for both the swipe over the video and the timeline drag. */
@Composable
internal fun SeekHud(
    hud: PlayerHud.Seek,
    previewUri: String?,
    chapters: List<Chapter>,
    modifier: Modifier = Modifier,
) {
    SeekHudContent(
        hud = hud,
        frame = previewUri?.let { previewFrame(it, hud.targetMs) },
        chapter = Chapters.indexAt(chapters, hud.targetMs).let { index ->
            chapters.getOrNull(index)?.displayTitle(index)
        },
        modifier = modifier,
    )
}

@Composable
internal fun SeekHudContent(
    hud: PlayerHud.Seek,
    frame: ImageBitmap?,
    chapter: String?,
    modifier: Modifier = Modifier,
) {
    HudSurface(modifier) {
        Column(Modifier.padding(HudInset), horizontalAlignment = Alignment.CenterHorizontally) {
            if (frame != null) {
                Image(
                    frame,
                    contentDescription = null,
                    modifier = Modifier.widthIn(max = SeekFrameWidth).heightIn(max = 92.dp)
                        .aspectRatio(frame.width.toFloat() / frame.height)
                        .clip(HudInnerShape),
                )
            }
            Row(
                Modifier.padding(horizontal = SakuroSpacing.xs, vertical = HudInset),
                horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
            ) {
                Text(formatTime(hud.targetMs), maxLines = 1)
                Text(formatSeekDelta(hud.deltaMs), color = SakuroColors.AccentSakura, maxLines = 1)
            }
            if (chapter != null) {
                Text(
                    chapter,
                    Modifier.widthIn(max = SeekFrameWidth)
                        .padding(start = SakuroSpacing.xs, end = SakuroSpacing.xs, bottom = HudInset),
                    style = MaterialTheme.typography.labelSmall,
                    color = SakuroColors.TextMuted,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }
        }
    }
}

private val SeekFrameWidth = 156.dp
internal val SeekHudWidth = SeekFrameWidth + HudInset * 2

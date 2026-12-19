package com.rinwave.sakuro.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Captions
import com.composables.icons.lucide.CaptionsOff
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize
import com.composables.icons.lucide.Minimize
import com.composables.icons.lucide.PanelTopClose
import com.composables.icons.lucide.PanelTopOpen
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroOverlayIcon
import com.rinwave.sakuro.core.designsystem.sakuroOverlay
import com.rinwave.sakuro.core.player.PlayerState
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_feedback_fullscreen_entered
import com.rinwave.sakuro.feature.player.resources.player_feedback_fullscreen_exited
import com.rinwave.sakuro.feature.player.resources.player_feedback_muted
import com.rinwave.sakuro.feature.player.resources.player_feedback_paused
import com.rinwave.sakuro.feature.player.resources.player_feedback_playing
import com.rinwave.sakuro.feature.player.resources.player_feedback_seek_end
import com.rinwave.sakuro.feature.player.resources.player_feedback_seek_start
import com.rinwave.sakuro.feature.player.resources.player_feedback_seek_unavailable
import com.rinwave.sakuro.feature.player.resources.player_feedback_subtitles_off
import com.rinwave.sakuro.feature.player.resources.player_feedback_subtitles_on
import com.rinwave.sakuro.feature.player.resources.player_feedback_subtitles_unavailable
import com.rinwave.sakuro.feature.player.resources.player_feedback_system_bars_hidden
import com.rinwave.sakuro.feature.player.resources.player_feedback_system_bars_shown
import com.rinwave.sakuro.feature.player.resources.player_feedback_unmuted
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class ShortcutFeedback(val label: StringResource, val icon: () -> ImageVector) {
    PLAYING(Res.string.player_feedback_playing, { Lucide.Play }),
    PAUSED(Res.string.player_feedback_paused, { Lucide.Pause }),
    MUTED(Res.string.player_feedback_muted, { Lucide.VolumeX }),
    UNMUTED(Res.string.player_feedback_unmuted, { Lucide.Volume2 }),
    SUBTITLES_ON(Res.string.player_feedback_subtitles_on, { Lucide.Captions }),
    SUBTITLES_OFF(Res.string.player_feedback_subtitles_off, { Lucide.CaptionsOff }),
    SUBTITLES_UNAVAILABLE(Res.string.player_feedback_subtitles_unavailable, { Lucide.CircleAlert }),
    FULLSCREEN_ENTERED(Res.string.player_feedback_fullscreen_entered, { Lucide.Maximize }),
    FULLSCREEN_EXITED(Res.string.player_feedback_fullscreen_exited, { Lucide.Minimize }),
    SYSTEM_BARS_HIDDEN(Res.string.player_feedback_system_bars_hidden, { Lucide.PanelTopClose }),
    SYSTEM_BARS_SHOWN(Res.string.player_feedback_system_bars_shown, { Lucide.PanelTopOpen }),
    SEEK_START(Res.string.player_feedback_seek_start, { Lucide.SkipBack }),
    SEEK_END(Res.string.player_feedback_seek_end, { Lucide.SkipForward }),
    SEEK_UNAVAILABLE(Res.string.player_feedback_seek_unavailable, { Lucide.CircleAlert }),
}

internal fun fullscreenFeedback(enabled: Boolean, systemBars: Boolean): ShortcutFeedback = when {
    systemBars && enabled -> ShortcutFeedback.SYSTEM_BARS_HIDDEN
    systemBars -> ShortcutFeedback.SYSTEM_BARS_SHOWN
    enabled -> ShortcutFeedback.FULLSCREEN_ENTERED
    else -> ShortcutFeedback.FULLSCREEN_EXITED
}

internal fun PlayerState.failedSeekFeedback(seconds: Int): ShortcutFeedback = when {
    !canSeek() -> ShortcutFeedback.SEEK_UNAVAILABLE
    seconds < 0 -> ShortcutFeedback.SEEK_START
    else -> ShortcutFeedback.SEEK_END
}

@Composable
internal fun PlayerShortcutFeedback(feedback: ShortcutFeedback?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = feedback,
        modifier = modifier,
        contentAlignment = Alignment.TopEnd,
        transitionSpec = {
            val enter = fadeIn(tween(170)) + slideInVertically(tween(170)) { -it / 8 }
            (enter togetherWith fadeOut(tween(130))).using(SizeTransform(clip = false))
        },
        label = "playerShortcutFeedback",
    ) { current ->
        if (current != null) ShortcutFeedbackCard(current)
    }
}

@Composable
private fun ShortcutFeedbackCard(feedback: ShortcutFeedback) {
    val accent = when (feedback) {
        ShortcutFeedback.PAUSED, ShortcutFeedback.MUTED, ShortcutFeedback.SUBTITLES_OFF,
        ShortcutFeedback.FULLSCREEN_EXITED, ShortcutFeedback.SYSTEM_BARS_SHOWN,
        ShortcutFeedback.SEEK_START, ShortcutFeedback.SEEK_END -> SakuroColors.AccentLavender

        ShortcutFeedback.SUBTITLES_UNAVAILABLE, ShortcutFeedback.SEEK_UNAVAILABLE ->
            MaterialTheme.colorScheme.error

        else -> SakuroColors.AccentSakura
    }
    Row(
        modifier = Modifier.widthIn(min = 136.dp, max = 280.dp)
            .sakuroOverlay(RoundedCornerShape(18.dp), accent = accent)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(start = 9.dp, top = 9.dp, end = 16.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SakuroOverlayIcon(feedback.icon(), accent = accent)
        Text(
            stringResource(feedback.label),
            color = SakuroColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

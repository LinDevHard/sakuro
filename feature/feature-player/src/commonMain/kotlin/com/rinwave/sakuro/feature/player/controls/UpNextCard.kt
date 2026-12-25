package com.rinwave.sakuro.feature.player.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroOverlayCard
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.SakuroStrings
import com.rinwave.sakuro.core.designsystem.announced
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_up_next
import com.rinwave.sakuro.feature.player.resources.player_up_next_in
import com.rinwave.sakuro.feature.player.resources.player_up_next_play
import com.rinwave.sakuro.feature.player.resources.player_up_next_title
import org.jetbrains.compose.resources.stringResource

/** End-of-video card: the next file in the folder, with the autoplay countdown when it runs. */
@Composable
internal fun UpNextCard(
    title: String,
    secondsLeft: Int?,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Announced once: the countdown itself must not be read out every second.
    val announcement = stringResource(Res.string.player_up_next_title, title)
    SakuroOverlayCard(modifier.widthIn(max = 320.dp)) {
        Column(Modifier.padding(SakuroSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (secondsLeft != null) {
                    stringResource(Res.string.player_up_next_in, secondsLeft)
                } else {
                    stringResource(Res.string.player_up_next)
                },
                style = MaterialTheme.typography.labelMedium,
                color = SakuroColors.AccentSakura,
            )
            Text(
                text = title,
                modifier = Modifier.announced(announcement),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier.padding(top = SakuroSpacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SakuroAction(stringResource(Res.string.player_up_next_play), fillWidth = false, onClick = onPlay)
                if (secondsLeft != null) {
                    TextButton(onClick = onCancel) {
                        Text(stringResource(SakuroStrings.cancel), color = SakuroColors.TextPrimary)
                    }
                }
            }
        }
    }
}

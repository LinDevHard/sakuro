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
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.designsystem.SakuroAction
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroOverlayCard
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.designsystem.announced
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_auto_offer_accept
import com.rinwave.sakuro.feature.player.resources.player_auto_offer_decline
import com.rinwave.sakuro.feature.player.resources.player_auto_offer_text
import com.rinwave.sakuro.feature.player.resources.player_auto_offer_title
import org.jetbrains.compose.resources.stringResource

/** Suggests the Auto preset for the first anime, and says what it costs. */
@Composable
internal fun AutoUpscaleCard(onAccept: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val title = stringResource(Res.string.player_auto_offer_title)
    SakuroOverlayCard(modifier.widthIn(max = 320.dp)) {
        Column(Modifier.padding(SakuroSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.announced(title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(Res.string.player_auto_offer_text),
                style = MaterialTheme.typography.bodySmall,
                color = SakuroColors.TextMuted,
            )
            Row(
                Modifier.padding(top = SakuroSpacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SakuroAction(
                    stringResource(Res.string.player_auto_offer_accept),
                    fillWidth = false,
                    onClick = onAccept,
                )
                TextButton(onClick = onDecline) {
                    Text(stringResource(Res.string.player_auto_offer_decline), color = SakuroColors.TextPrimary)
                }
            }
        }
    }
}

package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.model.DisplayLimitStatus
import com.rinwave.sakuro.core.model.ThermalLevel
import com.rinwave.sakuro.core.player.UpscaleRuntimeState
import com.rinwave.sakuro.core.upscale.AdaptiveReason
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.player_processing_degraded
import com.rinwave.sakuro.feature.player.resources.player_processing_disabled
import com.rinwave.sakuro.feature.player.resources.player_processing_display_limited
import com.rinwave.sakuro.feature.player.resources.player_processing_display_reason
import com.rinwave.sakuro.feature.player.resources.player_processing_display_skipped
import com.rinwave.sakuro.feature.player.resources.player_processing_pending
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_frame_drops
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_low_battery
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_power_save
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_thermal_critical
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_thermal_light
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_thermal_moderate
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_thermal_severe
import com.rinwave.sakuro.feature.player.resources.player_processing_reason_unknown
import com.rinwave.sakuro.feature.player.resources.player_processing_reduced
import com.rinwave.sakuro.feature.player.resources.player_processing_unavailable
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun ProcessingStatusBanner(notice: ProcessingNotice) {
    val title = when (notice) {
        is ProcessingNotice.Adaptive -> stringResource(
            if (notice.outcome == ProcessingOutcome.DISABLED) {
                Res.string.player_processing_disabled
            } else {
                Res.string.player_processing_reduced
            },
            notice.level,
        )
        ProcessingNotice.RuntimePending -> stringResource(Res.string.player_processing_pending)
        is ProcessingNotice.DisplayLimited -> when (notice.status.kind) {
            DisplayLimitStatus.Kind.LIMITED -> stringResource(
                Res.string.player_processing_display_limited,
                notice.status.effectiveFactor.factorText(),
            )
            DisplayLimitStatus.Kind.SKIPPED -> stringResource(Res.string.player_processing_display_skipped)
        }
        is ProcessingNotice.RuntimeFallback -> stringResource(
            if (notice.state == UpscaleRuntimeState.PASSTHROUGH) {
                Res.string.player_processing_unavailable
            } else {
                Res.string.player_processing_degraded
            },
        )
    }
    val reason = when (notice) {
        is ProcessingNotice.Adaptive -> notice.reason.localizedText()
        is ProcessingNotice.RuntimeFallback ->
            notice.reason
                ?: stringResource(Res.string.player_processing_reason_unknown)
        ProcessingNotice.RuntimePending -> null
        is ProcessingNotice.DisplayLimited -> stringResource(
            Res.string.player_processing_display_reason,
            notice.status.screenHeight,
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SakuroColors.SurfaceElevated.copy(alpha = 0.94f),
        contentColor = SakuroColors.TextPrimary,
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(max = 520.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Lucide.Activity,
                contentDescription = null,
                tint = SakuroColors.AccentSakura,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SakuroColors.TextPrimary,
                )
                reason?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = SakuroColors.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 2.0 → "2", 1.5 → "1.5", 1.33 → "1.33". */
private fun Float.factorText(): String = if (this % 1f == 0f) toInt().toString() else toString()

@Composable
private fun AdaptiveReason.localizedText(): String = when (this) {
    is AdaptiveReason.Thermal -> stringResource(
        when (level) {
            ThermalLevel.NONE,
            ThermalLevel.LIGHT -> Res.string.player_processing_reason_thermal_light
            ThermalLevel.MODERATE -> Res.string.player_processing_reason_thermal_moderate
            ThermalLevel.SEVERE -> Res.string.player_processing_reason_thermal_severe
            ThermalLevel.CRITICAL -> Res.string.player_processing_reason_thermal_critical
        },
    )
    is AdaptiveReason.FrameDrops -> stringResource(
        Res.string.player_processing_reason_frame_drops,
        percent.roundToInt(),
    )
    AdaptiveReason.PowerSave -> stringResource(Res.string.player_processing_reason_power_save)
    is AdaptiveReason.LowBattery -> stringResource(Res.string.player_processing_reason_low_battery, percent)
}

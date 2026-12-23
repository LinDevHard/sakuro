package com.rinwave.sakuro.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun SakuroSkeleton(label: String) {
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(SakuroMotion.PulseMillis), RepeatMode.Reverse),
    )
    Column(
        Modifier.semantics { contentDescription = label }.graphicsLayer { alpha = pulse },
        verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
    ) {
        repeat(3) { index ->
            Row(
                Modifier.fillMaxWidth().background(SakuroColors.SurfaceElevated, MaterialTheme.shapes.medium)
                    .padding(SakuroSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
            ) {
                val bar = Modifier
                    .background(SakuroColors.TextMuted.copy(alpha = 0.35f), MaterialTheme.shapes.extraSmall)
                Box(Modifier.size(SakuroSize.icon).then(bar))
                Box(Modifier.fillMaxWidth(0.9f - index * 0.14f).height(12.dp).then(bar))
            }
        }
    }
}

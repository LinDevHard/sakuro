package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The small heading above a group of rows in a panel or a dialog. */
@Composable
fun SectionLabel(label: StringResource) {
    Text(
        stringResource(label).uppercase(),
        Modifier.padding(start = SakuroSpacing.sm, top = SakuroSpacing.xs, bottom = SakuroSpacing.xxs)
            .semantics { heading() },
        style = MaterialTheme.typography.labelSmall,
        color = SakuroColors.TextMuted,
    )
}

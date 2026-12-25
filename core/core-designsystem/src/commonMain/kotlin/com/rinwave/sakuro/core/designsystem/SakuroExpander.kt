package com.rinwave.sakuro.core.designsystem

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus

/** A full-width button that shows or hides the content placed under it. */
@Composable
fun SakuroExpander(title: String, expanded: Boolean, onExpandedChange: (Boolean) -> Unit) {
    TextButton(
        onClick = { onExpandedChange(!expanded) },
        modifier = Modifier.fillMaxWidth().expandable(expanded, onExpandedChange),
    ) {
        Text(title, Modifier.weight(1f), textAlign = TextAlign.Start)
        Icon(if (expanded) Lucide.Minus else Lucide.Plus, null, Modifier.size(SakuroSize.icon))
    }
}

/** Tells screen readers whether the content behind a button is open. */
fun Modifier.expandable(expanded: Boolean, onExpandedChange: (Boolean) -> Unit): Modifier = semantics {
    if (expanded) {
        collapse {
            onExpandedChange(false)
            true
        }
    } else {
        expand {
            onExpandedChange(true)
            true
        }
    }
}

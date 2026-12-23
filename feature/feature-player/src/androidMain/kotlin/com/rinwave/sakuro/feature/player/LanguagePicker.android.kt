package com.rinwave.sakuro.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroDialog
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.online_clear
import com.rinwave.sakuro.feature.player.resources.online_empty
import com.rinwave.sakuro.feature.player.resources.online_find
import com.rinwave.sakuro.feature.player.resources.online_language
import org.jetbrains.compose.resources.stringResource
import java.text.Collator
import java.util.Locale

private class Language(val code: String, english: String, display: Locale) {
    private val locale = Locale.forLanguageTag(code)
    private val localized = locale.getDisplayName(display)
    val title = if (code in specialCodes || localized == code) {
        english
    } else {
        localized.replaceFirstChar { it.titlecase(display) }
    }
    val keywords = "$code $title $english ${locale.getDisplayName(locale)}"
}

// Service-specific identifiers that differ from BCP 47.
private val specialCodes = setOf(
    "at", "ze", "zh-ca", "pr", "ex", "ma", "me", "pm", "sx", "az-zb", "sp", "ea", "sy", "tm-td", "tp",
)

@Composable
internal fun LanguagePicker(value: String, enabled: Boolean, select: (String) -> Unit) {
    val display = Locale.getDefault()
    val options = remember(display) {
        val collator = Collator.getInstance(display)
        subtitleLanguages.map { (code, name) -> Language(code, name, display) }
            .sortedWith { a, b -> collator.compare(a.title, b.title) }
    }
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.online_language)
    val current = options.first { it.code == value }
    Surface(
        onClick = { open = true },
        enabled = enabled,
        color = SakuroColors.SurfaceElevated,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SakuroSpacing.md, vertical = SakuroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.sm),
        ) {
            Icon(Lucide.Languages, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.AccentSakura)
            Column(Modifier.weight(1f)) {
                Text(label, color = SakuroColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                Text(current.title, style = MaterialTheme.typography.titleSmall)
            }
            Icon(Lucide.ChevronRight, null, Modifier.size(SakuroSize.icon), tint = SakuroColors.TextMuted)
        }
    }
    if (!open) return
    var filter by remember { mutableStateOf("") }
    val matches = remember(filter, options, value) {
        options.filter { it.keywords.contains(filter.trim(), ignoreCase = true) }
            .sortedByDescending { it.code == value }
    }
    SakuroDialog(label, Lucide.Languages, close = { open = false }) {
        OutlinedTextField(
            filter, { filter = it },
            modifier = Modifier.fillMaxWidth().padding(bottom = SakuroSpacing.sm),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            leadingIcon = { Icon(Lucide.Search, null, Modifier.size(SakuroSize.icon)) },
            placeholder = { Text(stringResource(Res.string.online_find)) },
            trailingIcon = {
                if (filter.isNotEmpty()) {
                    IconButton(onClick = { filter = "" }) {
                        Icon(Lucide.X, stringResource(Res.string.online_clear), Modifier.size(SakuroSize.icon))
                    }
                }
            },
        )
        if (matches.isEmpty()) Text(stringResource(Res.string.online_empty))
        LazyColumn(Modifier.weight(1f)) {
            items(matches, key = { it.code }) { item ->
                val selected = item.code == value
                val tint = if (selected) SakuroColors.AccentSakura else SakuroColors.TextPrimary
                Surface(
                    onClick = {
                        select(item.code)
                        open = false
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) tint.copy(alpha = 0.12f) else SakuroColors.Surface,
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = SakuroSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.title, Modifier.weight(1f), color = tint)
                        if (selected) Icon(Lucide.Check, null, Modifier.size(SakuroSize.icon), tint = tint)
                        Text(
                            item.code.uppercase(),
                            Modifier.padding(start = SakuroSpacing.sm),
                            style = MaterialTheme.typography.labelSmall,
                            color = SakuroColors.TextMuted,
                        )
                    }
                }
            }
        }
    }
}

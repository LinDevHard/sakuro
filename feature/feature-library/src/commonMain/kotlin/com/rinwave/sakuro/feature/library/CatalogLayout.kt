package com.rinwave.sakuro.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.composables.icons.lucide.Grid2x2
import com.composables.icons.lucide.List
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.ThumbnailSize
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.catalog_quick_grid
import com.rinwave.sakuro.feature.library.resources.catalog_quick_largecards
import com.rinwave.sakuro.feature.library.resources.catalog_quick_list
import com.rinwave.sakuro.feature.library.resources.catalog_switch
import org.jetbrains.compose.resources.stringResource

private fun ThumbnailSize.width(small: Int, medium: Int, large: Int) = when (this) {
    ThumbnailSize.Small -> small.dp
    ThumbnailSize.Medium -> medium.dp
    ThumbnailSize.Large -> large.dp
}

internal fun CatalogPreferences.columns(): GridCells = when (view) {
    CatalogView.List -> GridCells.Fixed(1)
    CatalogView.Grid -> GridCells.Adaptive(thumbnail.width(104, 148, 216))
    CatalogView.LargeCards -> GridCells.Adaptive(thumbnail.width(240, 320, 420))
}

@Composable
internal fun CatalogLayout(
    catalog: CatalogPreferences,
    thumbnail: @Composable (Modifier) -> Unit,
    details: @Composable () -> Unit,
) {
    if (catalog.view == CatalogView.List) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            thumbnail(Modifier.width(catalog.thumbnail.width(104, 128, 156)))
            details()
        }
    } else {
        Column {
            thumbnail(Modifier.fillMaxWidth())
            details()
        }
    }
}

@Composable
internal fun ViewButton(current: CatalogView, onView: (CatalogView) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        IconButton(onClick = { expanded = true }) {
            Icon(
                when (current) {
                    CatalogView.Grid -> Lucide.Grid2x2
                    CatalogView.List -> Lucide.List
                    CatalogView.LargeCards -> Lucide.Square
                },
                stringResource(Res.string.catalog_switch),
                tint = SakuroColors.AccentSakura,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CatalogView.entries.forEach { view ->
                val label = when (view) {
                    CatalogView.Grid -> Res.string.catalog_quick_grid
                    CatalogView.List -> Res.string.catalog_quick_list
                    CatalogView.LargeCards -> Res.string.catalog_quick_largecards
                }
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    trailingIcon = { if (current == view) Icon(Lucide.Check, null) },
                    onClick = {
                        expanded = false
                        onView(view)
                    },
                )
            }
        }
    }
}

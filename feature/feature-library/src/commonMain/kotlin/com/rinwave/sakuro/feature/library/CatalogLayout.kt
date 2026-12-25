package com.rinwave.sakuro.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rinwave.sakuro.core.media.CatalogPreferences
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.ThumbnailSize

private fun ThumbnailSize.width(small: Int, medium: Int, large: Int) = when (this) {
    ThumbnailSize.Small -> small.dp
    ThumbnailSize.Medium -> medium.dp
    ThumbnailSize.Large -> large.dp
}

/** Grid cards get wider in an [expanded] window instead of lining up in many tiny columns. */
internal fun CatalogPreferences.columns(expanded: Boolean): GridCells = when (view) {
    CatalogView.List -> GridCells.Fixed(1)
    CatalogView.Grid -> GridCells.Adaptive(
        if (expanded) thumbnail.width(148, 196, 264) else thumbnail.width(104, 148, 216),
    )
    CatalogView.LargeCards -> GridCells.Adaptive(thumbnail.width(240, 320, 420))
}

/** Places a card's artwork beside its details in the list view and above them in the others. */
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

package com.rinwave.sakuro.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Grid2x2
import com.composables.icons.lucide.List
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.rinwave.sakuro.core.designsystem.SakuroChoice
import com.rinwave.sakuro.core.designsystem.SakuroColors
import com.rinwave.sakuro.core.designsystem.SakuroSectionHeader
import com.rinwave.sakuro.core.designsystem.SakuroSegment
import com.rinwave.sakuro.core.designsystem.SakuroSegmented
import com.rinwave.sakuro.core.designsystem.SakuroSize
import com.rinwave.sakuro.core.designsystem.SakuroSpacing
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.LibrarySort
import com.rinwave.sakuro.core.media.SortOrder
import com.rinwave.sakuro.feature.library.resources.Res
import com.rinwave.sakuro.feature.library.resources.catalog_quick_grid
import com.rinwave.sakuro.feature.library.resources.catalog_quick_largecards
import com.rinwave.sakuro.feature.library.resources.catalog_quick_list
import com.rinwave.sakuro.feature.library.resources.display_view
import com.rinwave.sakuro.feature.library.resources.sort_ascending
import com.rinwave.sakuro.feature.library.resources.sort_by
import com.rinwave.sakuro.feature.library.resources.sort_descending
import org.jetbrains.compose.resources.stringResource

private const val LARGE_FONT_SCALE = 1.3f

/** How the catalog looks and in what order: the layout, the sort field and its direction. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DisplaySheet(
    view: CatalogView,
    order: SortOrder,
    onView: (CatalogView) -> Unit,
    onField: (LibrarySort) -> Unit,
    onToggleDirection: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SakuroColors.Surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = SakuroSpacing.md).padding(bottom = SakuroSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
        ) {
            // Large text needs whole rows; side by side the labels would be cut off.
            val roomy = LocalDensity.current.fontScale > LARGE_FONT_SCALE
            SakuroSectionHeader(stringResource(Res.string.display_view))
            ViewChoice(view, onView, asRows = roomy)
            SakuroSectionHeader(
                stringResource(Res.string.sort_by),
                Modifier.padding(top = SakuroSpacing.sm),
                trailing = if (roomy) null else ({ DirectionToggle(order.descending, onToggleDirection) }),
            )
            if (roomy) DirectionToggle(order.descending, onToggleDirection)
            Column(Modifier.selectableGroup()) {
                LibrarySort.entries.forEach { field ->
                    SakuroChoice(field.label(), selected = field == order.field) {
                        if (field != order.field) onField(field)
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewChoice(selected: CatalogView, onSelect: (CatalogView) -> Unit, asRows: Boolean) {
    val views = listOf(
        SakuroSegment(CatalogView.Grid, stringResource(Res.string.catalog_quick_grid), Lucide.Grid2x2),
        SakuroSegment(CatalogView.List, stringResource(Res.string.catalog_quick_list), Lucide.List),
        SakuroSegment(CatalogView.LargeCards, stringResource(Res.string.catalog_quick_largecards), Lucide.Square),
    )
    if (asRows) {
        Column(Modifier.selectableGroup()) {
            views.forEach { SakuroChoice(it.label, selected = it.value == selected) { onSelect(it.value) } }
        }
    } else {
        SakuroSegmented(views, selected, onSelect)
    }
}

@Composable
private fun DirectionToggle(descending: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(SakuroColors.SurfaceElevated)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = SakuroSize.touchTarget).padding(horizontal = SakuroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SakuroSpacing.xs),
    ) {
        Icon(
            if (descending) Lucide.ArrowDown else Lucide.ArrowUp,
            contentDescription = null,
            tint = SakuroColors.TextMuted,
            modifier = Modifier.size(SakuroSize.icon),
        )
        Text(
            stringResource(if (descending) Res.string.sort_descending else Res.string.sort_ascending),
            style = MaterialTheme.typography.labelMedium,
            color = SakuroColors.TextPrimary,
        )
    }
}

package com.rinwave.sakuro.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Grid2x2
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.rinwave.sakuro.core.designsystem.SakuroChip
import com.rinwave.sakuro.core.designsystem.SettingSwitchRow
import com.rinwave.sakuro.core.designsystem.SettingsPanel
import com.rinwave.sakuro.core.media.CatalogView
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.StartTab
import com.rinwave.sakuro.core.media.ThumbnailSize
import com.rinwave.sakuro.feature.settings.resources.Res
import com.rinwave.sakuro.feature.settings.resources.catalog_display
import com.rinwave.sakuro.feature.settings.resources.catalog_folders
import com.rinwave.sakuro.feature.settings.resources.catalog_grid
import com.rinwave.sakuro.feature.settings.resources.catalog_groupbydate
import com.rinwave.sakuro.feature.settings.resources.catalog_groupbydate_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_hidewatched
import com.rinwave.sakuro.feature.settings.resources.catalog_hidewatched_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_large
import com.rinwave.sakuro.feature.settings.resources.catalog_largecards
import com.rinwave.sakuro.feature.settings.resources.catalog_last
import com.rinwave.sakuro.feature.settings.resources.catalog_list
import com.rinwave.sakuro.feature.settings.resources.catalog_medium
import com.rinwave.sakuro.feature.settings.resources.catalog_metadata
import com.rinwave.sakuro.feature.settings.resources.catalog_showcontinue
import com.rinwave.sakuro.feature.settings.resources.catalog_showcontinue_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_showduration
import com.rinwave.sakuro.feature.settings.resources.catalog_showduration_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_showresolution
import com.rinwave.sakuro.feature.settings.resources.catalog_showresolution_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_showsize
import com.rinwave.sakuro.feature.settings.resources.catalog_showsize_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_showstatus
import com.rinwave.sakuro.feature.settings.resources.catalog_showstatus_desc
import com.rinwave.sakuro.feature.settings.resources.catalog_small
import com.rinwave.sakuro.feature.settings.resources.catalog_start
import com.rinwave.sakuro.feature.settings.resources.catalog_thumbnail
import com.rinwave.sakuro.feature.settings.resources.catalog_videos
import com.rinwave.sakuro.feature.settings.resources.catalog_view
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LibrarySettingsTab(store: LibraryPreferencesStore) {
    val prefs by store.catalog.collectAsState()
    CatalogChoice(
        Res.string.catalog_view,
        Lucide.Grid2x2,
        prefs.view,
        listOf(
            CatalogView.Grid to Res.string.catalog_grid,
            CatalogView.List to Res.string.catalog_list,
            CatalogView.LargeCards to Res.string.catalog_largecards,
        ),
    ) { value -> store.updateCatalog { it.copy(view = value) } }
    CatalogChoice(
        Res.string.catalog_thumbnail,
        Lucide.Image,
        prefs.thumbnail,
        listOf(
            ThumbnailSize.Small to Res.string.catalog_small,
            ThumbnailSize.Medium to Res.string.catalog_medium,
            ThumbnailSize.Large to Res.string.catalog_large,
        ),
    ) { value -> store.updateCatalog { it.copy(thumbnail = value) } }
    CatalogChoice(
        Res.string.catalog_start,
        Lucide.Folder,
        prefs.start,
        listOf(
            StartTab.Videos to Res.string.catalog_videos,
            StartTab.Folders to Res.string.catalog_folders,
            StartTab.Last to Res.string.catalog_last,
        ),
    ) { value -> store.updateCatalog { it.copy(start = value) } }
    SettingsPanel(stringResource(Res.string.catalog_display), Lucide.Eye) {
        SettingSwitchRow(
            stringResource(Res.string.catalog_showcontinue),
            stringResource(Res.string.catalog_showcontinue_desc),
            prefs.showContinue,
            { value -> store.updateCatalog { it.copy(showContinue = value) } },
        )
        SettingSwitchRow(
            stringResource(Res.string.catalog_showstatus),
            stringResource(Res.string.catalog_showstatus_desc),
            prefs.showStatus,
            { value -> store.updateCatalog { it.copy(showStatus = value) } },
        )
        SettingSwitchRow(
            stringResource(Res.string.catalog_groupbydate),
            stringResource(Res.string.catalog_groupbydate_desc),
            prefs.groupByDate,
            { value -> store.updateCatalog { it.copy(groupByDate = value) } },
        )
        SettingSwitchRow(
            stringResource(Res.string.catalog_hidewatched),
            stringResource(Res.string.catalog_hidewatched_desc),
            prefs.hideWatched,
            { value -> store.updateCatalog { it.copy(hideWatched = value) } },
        )
    }
    SettingsPanel(stringResource(Res.string.catalog_metadata), Lucide.Film) {
        SettingSwitchRow(
            stringResource(Res.string.catalog_showresolution),
            stringResource(Res.string.catalog_showresolution_desc),
            prefs.showResolution,
            { value -> store.updateCatalog { it.copy(showResolution = value) } },
        )
        SettingSwitchRow(
            stringResource(Res.string.catalog_showsize),
            stringResource(Res.string.catalog_showsize_desc),
            prefs.showSize,
            { value -> store.updateCatalog { it.copy(showSize = value) } },
        )
        SettingSwitchRow(
            stringResource(Res.string.catalog_showduration),
            stringResource(Res.string.catalog_showduration_desc),
            prefs.showDuration,
            { value -> store.updateCatalog { it.copy(showDuration = value) } },
        )
    }
}

@Composable
private fun <T> CatalogChoice(
    title: StringResource,
    icon: ImageVector,
    selected: T,
    options: List<Pair<T, StringResource>>,
    onSelect: (T) -> Unit,
) {
    SettingsPanel(stringResource(title), icon) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, label) ->
                SakuroChip(value == selected, { onSelect(value) }, { Text(stringResource(label)) })
            }
        }
    }
}

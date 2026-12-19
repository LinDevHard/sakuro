package com.rinwave.sakuro.core.media

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CatalogView { Grid, List, LargeCards }

enum class ThumbnailSize { Medium, Small, Large }

enum class StartTab { Videos, Folders, Last }

data class CatalogPreferences(
    val view: CatalogView = CatalogView.Grid,
    val thumbnail: ThumbnailSize = ThumbnailSize.Medium,
    val start: StartTab = StartTab.Videos,
    val showContinue: Boolean = true,
    val showStatus: Boolean = true,
    val showResolution: Boolean = false,
    val showSize: Boolean = false,
    val showDuration: Boolean = true,
    val groupByDate: Boolean = true,
    val hideWatched: Boolean = false,
)

fun List<VideoItem>.visibleVideos(hideWatched: Boolean, watched: Set<String>): List<VideoItem> =
    if (hideWatched) filterNot { it.uri in watched } else this

class LibraryPreferencesStore(private val settings: Settings = Settings()) {

    private val mutableCatalog = MutableStateFlow(
        CatalogPreferences(
            view = readEnum("library_view", CatalogView.Grid),
            thumbnail = readEnum("library_thumbnail", ThumbnailSize.Medium),
            start = readEnum("library_start", StartTab.Videos),
            showContinue = settings.getBoolean("library_showContinue", true),
            showStatus = settings.getBoolean("library_showStatus", true),
            showResolution = settings.getBoolean("library_showResolution", false),
            showSize = settings.getBoolean("library_showSize", false),
            showDuration = settings.getBoolean("library_showDuration", true),
            groupByDate = settings.getBoolean("library_groupByDate", true),
            hideWatched = settings.getBoolean("library_hideWatched", false),
        ),
    )
    val catalog = mutableCatalog.asStateFlow()

    private inline fun <reified T : Enum<T>> readEnum(key: String, fallback: T): T {
        val name = settings.getStringOrNull(key)
        return enumValues<T>().firstOrNull { it.name == name } ?: fallback
    }

    fun updateCatalog(transform: (CatalogPreferences) -> CatalogPreferences) {
        val value = transform(catalog.value)
        settings.putString("library_view", value.view.name)
        settings.putString("library_thumbnail", value.thumbnail.name)
        settings.putString("library_start", value.start.name)
        settings.putBoolean("library_showContinue", value.showContinue)
        settings.putBoolean("library_showStatus", value.showStatus)
        settings.putBoolean("library_showResolution", value.showResolution)
        settings.putBoolean("library_showSize", value.showSize)
        settings.putBoolean("library_showDuration", value.showDuration)
        settings.putBoolean("library_groupByDate", value.groupByDate)
        settings.putBoolean("library_hideWatched", value.hideWatched)
        mutableCatalog.value = value
    }

    fun rememberTab(folders: Boolean) = settings.putBoolean("library_last_folders", folders)

    fun startsInFolders(): Boolean = when (catalog.value.start) {
        StartTab.Videos -> false
        StartTab.Folders -> true
        StartTab.Last -> settings.getBoolean("library_last_folders", false)
    }

    private val _sortOrder = MutableStateFlow(load())
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    fun setSortOrder(order: SortOrder) {
        settings.putString(KEY_FIELD, order.field.name)
        settings.putBoolean(KEY_DESC, order.descending)
        _sortOrder.value = order
    }

    private fun load(): SortOrder {
        val field = settings.getStringOrNull(KEY_FIELD)
            ?.let { name -> LibrarySort.entries.firstOrNull { it.name == name } }
            ?: return SortOrder()
        return SortOrder(field, settings.getBoolean(KEY_DESC, field.defaultDescending))
    }

    private companion object {
        const val KEY_FIELD = "library_sort_field"
        const val KEY_DESC = "library_sort_desc"
    }
}

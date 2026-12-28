package com.rinwave.sakuro.feature.library

import com.arkivanov.decompose.ComponentContext
import com.rinwave.sakuro.core.media.FolderChoicesStore
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.media.MediaCatalogRepository
import com.rinwave.sakuro.core.media.PlaybackHistoryStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.koin.core.module.Module
import org.koin.dsl.module

/** What the library asks its host to do; the host owns navigation. */
public sealed interface LibraryOutput {
    /** [resume]: the user asked to continue, so the player goes on from the saved position at once. */
    public data class OpenVideo(val uri: String, val title: String, val resume: Boolean = false) : LibraryOutput

    public data object OpenSettings : LibraryOutput
}

/** The ways to look at the library; the host offers them in its navigation. */
public enum class LibraryTab { Videos, Folders }

/** Creates [LibraryComponent]s; the only way to build one outside this module. */
public fun interface LibraryComponentFactory {
    public fun create(context: ComponentContext, onOutput: (LibraryOutput) -> Unit): LibraryComponent
}

/** [organizeOn] sorts and groups the library, which takes a while for a large one. */
public fun LibraryComponentFactory(
    catalog: MediaCatalogRepository,
    preferences: LibraryPreferencesStore,
    history: PlaybackHistoryStore,
    folderChoices: FolderChoicesStore,
    organizeOn: CoroutineDispatcher = Dispatchers.Default,
): LibraryComponentFactory = LibraryComponentFactory { context, onOutput ->
    LibraryComponent(context, catalog, preferences, history, folderChoices, organizeOn, onOutput)
}

/** Registers [LibraryComponentFactory]; platform modules provide the library and stores. */
public val libraryFeatureModule: Module = module {
    single { LibraryComponentFactory(get(), get(), get(), get()) }
}

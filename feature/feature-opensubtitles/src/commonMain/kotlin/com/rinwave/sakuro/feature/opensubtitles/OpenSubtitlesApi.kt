package com.rinwave.sakuro.feature.opensubtitles

import com.arkivanov.decompose.ComponentContext
import com.rinwave.sakuro.core.model.MediaSource
import com.rinwave.sakuro.core.network.OpenSubtitles
import com.rinwave.sakuro.core.network.SubtitleFile
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.ui.componentScope
import kotlinx.coroutines.CoroutineScope
import org.koin.core.module.Module
import org.koin.dsl.module

/** Creates the feature's state holders; they live as long as the [ComponentContext] they are given. */
public class OpenSubtitlesFactory(
    private val service: OpenSubtitles,
    private val settings: SakuroSettings,
) {
    /** For the app settings. */
    public fun account(context: ComponentContext): SubtitleAccount = account(context.componentScope())

    /** For a player showing [media]; [attach] returns whether the player picked the file up. */
    public fun search(
        context: ComponentContext,
        media: MediaSource,
        attach: suspend (SubtitleFile) -> Boolean,
    ): SubtitleSearch {
        val scope = context.componentScope()
        return SubtitleSearch(service, media, scope, account(scope), attach)
    }

    private fun account(scope: CoroutineScope) =
        SubtitleAccount(service, scope, { settings.subtitlePreferences.value.preferredLanguage })
}

/** Registers [OpenSubtitlesFactory]; platform modules provide [OpenSubtitles]. */
public val openSubtitlesFeatureModule: Module = module {
    single { OpenSubtitlesFactory(get(), get()) }
}

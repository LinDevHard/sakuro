package com.rinwave.sakuro.feature.settings

import com.arkivanov.decompose.ComponentContext

/** Root settings screen: the list of sections that drill down into their own screens. */
@Suppress("LongParameterList") // Injected services and navigation callbacks.
internal class SettingsMenuComponent(
    componentContext: ComponentContext,
    val version: String,
    val onBack: () -> Unit,
    val onOpenLibrary: () -> Unit,
    val onOpenPlayback: () -> Unit,
    val onOpenUpscale: () -> Unit,
    val onOpenControls: () -> Unit,
    val onOpenAdvanced: () -> Unit,
    val onOpenAbout: () -> Unit,
) : ComponentContext by componentContext

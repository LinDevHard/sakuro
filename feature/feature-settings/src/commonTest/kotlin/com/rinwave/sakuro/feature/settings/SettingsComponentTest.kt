package com.rinwave.sakuro.feature.settings

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.rinwave.sakuro.core.media.LibraryPreferencesStore
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.NoMediaCache
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.rinwave.sakuro.core.upscale.NoopShaderInspector
import com.rinwave.sakuro.core.upscale.NoopUserShaderStore
import com.rinwave.sakuro.core.upscale.PinnedPresetStore
import com.rinwave.sakuro.core.upscale.PresetStores
import com.rinwave.sakuro.core.upscale.UserPresetStore
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsComponentTest {

    /** Settings only list the engines; none is ever created. */
    private object UnusedEngineFactory : PlayerEngineFactory {
        override val type = EngineType.FAKE
        override val features = emptySet<EngineFeature>()
        override fun create(): PlayerEngine = error("not used")
    }

    private val lifecycle = LifecycleRegistry()
    private lateinit var component: SettingsComponent

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        component = SettingsComponent(
            componentContext = DefaultComponentContext(lifecycle),
            settings = SakuroSettings(defaultEngine = EngineType.FAKE, settings = MapSettings()),
            engineRegistry = EngineRegistry(listOf(UnusedEngineFactory)),
            presetStores = PresetStores(UserPresetStore(MapSettings()), PinnedPresetStore(MapSettings())),
            userShaderStore = NoopUserShaderStore(),
            shaderInspector = NoopShaderInspector(),
            mediaCache = NoMediaCache(),
            library = LibraryPreferencesStore(MapSettings()),
            onOutput = {},
        )
        lifecycle.resume()
    }

    @AfterTest
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
    }

    @Test
    fun repeatedTapOnASectionOpensItOnce() {
        val menu = assertIs<SettingsComponent.Child.Menu>(component.stack.value.active.instance).component
        val sections = with(menu) {
            listOf(onOpenLibrary, onOpenPlayback, onOpenUpscale, onOpenControls, onOpenAdvanced, onOpenAbout)
        }

        sections.forEach { open ->
            open()
            open()
            assertEquals(2, component.stack.value.items.size)
            component.pop()
        }
    }

    @Test
    fun repeatedTapOnSupportOpensItOnce() {
        component.openSupport()
        component.openSupport()

        assertEquals(2, component.stack.value.items.size)
        assertIs<SettingsComponent.Child.Support>(component.stack.value.active.instance)
    }
}

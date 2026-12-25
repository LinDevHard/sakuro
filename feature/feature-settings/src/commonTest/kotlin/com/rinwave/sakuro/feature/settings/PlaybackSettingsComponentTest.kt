package com.rinwave.sakuro.feature.settings

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.rinwave.sakuro.core.model.EngineType
import com.rinwave.sakuro.core.player.EngineFeature
import com.rinwave.sakuro.core.player.EngineRegistry
import com.rinwave.sakuro.core.player.NoMediaCache
import com.rinwave.sakuro.core.player.PlayerEngine
import com.rinwave.sakuro.core.player.PlayerEngineFactory
import com.rinwave.sakuro.core.settings.SakuroSettings
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackSettingsComponentTest {

    private class Factory(override val type: EngineType) : PlayerEngineFactory {
        override val features = emptySet<EngineFeature>()
        override fun create(): PlayerEngine = error("not used")
    }

    private fun component(vararg engines: EngineType) = PlaybackSettingsComponent(
        componentContext = DefaultComponentContext(LifecycleRegistry()),
        settings = SakuroSettings(defaultEngine = EngineType.MEDIA3, settings = MapSettings()),
        engineRegistry = EngineRegistry(engines.map(::Factory)),
        mediaCache = NoMediaCache(),
    )

    @Test
    fun aSavedEngineMissingFromTheBuildShowsTheOneThatPlays() {
        assertEquals(EngineType.MEDIA3, component(EngineType.MEDIA3).effectiveEngine(EngineType.FAKE))
    }

    @Test
    fun anAvailableSavedEngineStaysSelected() {
        assertEquals(
            EngineType.MPV,
            component(EngineType.MEDIA3, EngineType.MPV).effectiveEngine(EngineType.MPV),
        )
    }
}

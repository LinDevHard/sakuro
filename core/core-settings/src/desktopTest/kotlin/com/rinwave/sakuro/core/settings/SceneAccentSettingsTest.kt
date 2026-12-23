package com.rinwave.sakuro.core.settings

import com.rinwave.sakuro.core.model.EngineType
import com.russhwolf.settings.PreferencesSettings
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

class SceneAccentSettingsTest {
    @Test
    fun sceneAccentIsOptInAndPersists() {
        val node = Preferences.userRoot().node("sakuro-test-${UUID.randomUUID()}")
        try {
            val storage = PreferencesSettings(node)
            fun settings() = SakuroSettings(EngineType.MEDIA3, storage)
            assertEquals(false, settings().sceneAccent.value)
            settings().setSceneAccent(true)
            assertEquals(true, settings().sceneAccent.value)
            settings().setSceneAccent(false)
            assertEquals(false, settings().sceneAccent.value)
        } finally {
            node.removeNode()
        }
    }
}

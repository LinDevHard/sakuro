package com.rinwave.sakuro.core.media

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class FolderChoicesStoreTest {
    private val settings = MapSettings()

    @Test
    fun choicesSurviveARestartAndStayInTheirFolder() {
        val store = FolderChoicesStore(settings)
        store.update("show") { it.copy(audio = TrackChoice("ja", "Japanese"), subtitlesOff = true) }
        store.update("show") { it.copy(presetId = "anime-hd") }

        val restored = FolderChoicesStore(settings)

        assertEquals(FolderChoices(TrackChoice("ja", "Japanese"), null, true, "anime-hd"), restored.choicesFor("show"))
        assertEquals(FolderChoices(), restored.choicesFor("other"))
    }

    @Test
    fun damagedDataCountsAsNothingRemembered() {
        settings.putString("folder_choices", "{broken")
        assertEquals(FolderChoices(), FolderChoicesStore(settings).choicesFor("show"))
    }

    @Test
    fun theFolderChangedLongestAgoIsForgottenFirst() {
        val store = FolderChoicesStore(settings)
        repeat(FolderChoicesStore.MAX_FOLDERS) { i -> store.update("$i") { it.copy(presetId = "a") } }
        store.update("0") { it.copy(presetId = "b") }
        store.update("new") { it.copy(presetId = "a") }

        assertEquals("b", store.choicesFor("0").presetId)
        assertEquals(null, store.choicesFor("1").presetId)
    }
}

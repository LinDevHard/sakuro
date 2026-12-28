package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.media.TrackChoice
import com.rinwave.sakuro.core.model.NetworkMediaUri
import com.rinwave.sakuro.core.player.TrackInfo
import com.rinwave.sakuro.core.player.TrackSelection
import com.rinwave.sakuro.core.player.TrackType
import com.rinwave.sakuro.core.upscale.BuiltInPresets
import com.rinwave.sakuro.feature.player.PlayerFixture.Companion.EPISODE_1
import com.rinwave.sakuro.feature.player.PlayerFixture.Companion.EPISODE_2
import kotlinx.coroutines.flow.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FolderMemoryTest {

    @Test
    fun theNextEpisodeGetsTheSameAudioAndSubtitlesUnderOtherIds() = playerTest {
        openEpisode()
        tracks(audio("a1", "ru", selected = true), audio("a2", "ja"), sub("s1", "ru", "Signs"), sub("s2", "ru", "Full"))
        player.tracks.selectTrack(TrackSelection("a2", TrackType.AUDIO))
        player.tracks.selectTrack(TrackSelection("s2", TrackType.SUBTITLE))

        next()
        tracks(audio("b1", "ja"), audio("b2", "ru", selected = true), sub("t1", "ru", "Full"), sub("t2", "ru", "Signs"))

        assertEquals(
            listOf(TrackSelection("b1", TrackType.AUDIO), TrackSelection("t1", TrackType.SUBTITLE)),
            engine.selections,
        )
    }

    @Test
    fun subtitlesTurnedOffStayOffEvenWhenFilesArriveLater() = playerTest {
        openEpisode()
        tracks(sub("s1", "ru", selected = true))
        player.tracks.selectTrack(TrackSelection(null, TrackType.SUBTITLE))

        next()
        tracks(sub("t1", "ru"))
        assertTrue(engine.selections.isEmpty())
        tracks(sub("t1", "ru"), sub("t2", null, "2.srt", selected = true, external = true))

        assertEquals(listOf(TrackSelection(null, TrackType.SUBTITLE)), engine.selections)
    }

    @Test
    fun aChoiceInTheVideoWinsOverTheRememberedOne() = playerTest {
        folderChoices.update("folder") { it.copy(audio = TrackChoice("ja")) }
        openEpisode()
        tracks(audio("a1", "ja", selected = true), audio("a2", "ru"))
        player.tracks.selectTrack(TrackSelection("a2", TrackType.AUDIO))

        tracks(audio("a1", "ja"), audio("a2", "ru", selected = true))

        assertEquals(listOf(TrackSelection("a2", TrackType.AUDIO)), engine.selections)
        assertEquals("ru", folderChoices.choicesFor("folder").audio?.language)
    }

    @Test
    fun anAddedSubtitleFileIsNotReplacedByTheRememberedTrack() = playerTest {
        folderChoices.update("folder") { it.copy(subtitle = TrackChoice("ru")) }
        openEpisode()
        player.tracks.addSubtitle("file:///1.srt", "1.srt")

        tracks(sub("s1", "ru"), sub("s2", null, "1.srt", selected = true, external = true))

        assertTrue(engine.selections.isEmpty())
    }

    @Test
    fun aFolderKeepsItsPresetWhenTheDefaultChanges() = playerTest {
        openEpisode()
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        settings.setPresetId(BuiltInPresets.OFF.id)

        next()
        assertEquals(BuiltInPresets.ANIME_HD.id, player.upscale.selectedPresetId.value)
        assertEquals(BuiltInPresets.ANIME_HD, engine.profiles.single())

        pins.pin(EPISODE_1, BuiltInPresets.ANIME_SD.id)
        openEpisode()
        assertEquals(BuiltInPresets.ANIME_SD.id, player.upscale.selectedPresetId.value)
    }

    @Test
    fun aDeletedPresetFallsBackToTheDefault() = playerTest {
        folderChoices.update("folder") { it.copy(presetId = "deleted") }
        openEpisode()
        assertEquals(settings.presetId.value, player.upscale.selectedPresetId.value)
    }

    @Test
    fun aServerFolderIsRememberedToo() = playerTest {
        open(NetworkMediaUri("home", "/Show/1.mkv").toString())
        player.upscale.applyPreset(BuiltInPresets.ANIME_HD.id)
        settings.setPresetId(BuiltInPresets.OFF.id)

        open(NetworkMediaUri("home", "/Show/2.mkv").toString())
        assertEquals(BuiltInPresets.ANIME_HD.id, player.upscale.selectedPresetId.value)
        open(NetworkMediaUri("home", "/Other/1.mkv").toString())
        assertEquals(BuiltInPresets.OFF.id, player.upscale.selectedPresetId.value)
    }

    @Test
    fun choicesMadeBeforeTheFolderIsKnownAreStoredOnceItIs() = playerTest {
        val memory = FolderMemory(folderChoices)
        memory.update { it.copy(presetId = "early") }
        assertNull(folderChoices.choicesFor("folder").presetId)

        memory.onFolderKnown("folder")

        assertEquals("early", folderChoices.choicesFor("folder").presetId)
        assertNull(memory.remembered.value?.presetId)
    }

    @Test
    fun tracksAreRecognizedByLanguageThenLabelThenPlace() {
        val signs = sub("1", "ru", "Signs")
        val full = sub("2", "RU", "Full")
        assertEquals(full, TrackChoice("ru", "Full").findIn(listOf(signs, full)))
        assertEquals(full, TrackChoice("ru", "Other", ordinal = 1).findIn(listOf(signs, full)))
        assertEquals(signs, TrackChoice("ru", "Other", ordinal = 5).findIn(listOf(signs, full)))
        assertEquals(signs, TrackChoice("ru-ru", "Signs").findIn(listOf(signs, full)))
        assertNull(TrackChoice("ja", "Full").findIn(listOf(signs, full)))
    }

    @Test
    fun subtitleFilesAreRecognizedByNameApartFromTheEpisodeNumber() {
        val files = listOf("Show 02.en.srt", "Show 02.ru.srt").map { sub(it, null, it, external = true) }
        assertEquals(files[1], TrackChoice(null, "Show 01.ru.srt", external = true).findIn(files))
        assertNull(TrackChoice(null, "Show 01.ru.srt", external = false).findIn(files))
    }

    /** Opens the second episode in a fresh engine state. */
    private fun PlayerFixture.next() {
        engine.state.update { it.copy(tracks = emptyList()) }
        engine.selections.clear()
        engine.profiles.clear()
        openEpisode(uri = EPISODE_2)
    }

    private fun PlayerFixture.tracks(vararg tracks: TrackInfo) =
        engine.state.update { it.copy(tracks = tracks.toList()) }

    private fun audio(id: String, language: String?, selected: Boolean = false) =
        TrackInfo(id, TrackType.AUDIO, "", language, selected)

    private fun sub(
        id: String,
        language: String?,
        label: String = "",
        selected: Boolean = false,
        external: Boolean = false,
    ) = TrackInfo(id, TrackType.SUBTITLE, label, language, selected, external)
}

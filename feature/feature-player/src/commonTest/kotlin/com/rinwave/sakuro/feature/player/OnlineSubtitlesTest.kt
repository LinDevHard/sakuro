package com.rinwave.sakuro.feature.player

import kotlin.test.Test
import kotlin.test.assertEquals

class OnlineSubtitlesTest {
    @Test
    fun savedLanguageWinsAndUnsupportedTagsFallBack() {
        assertEquals("ja", selectedLanguage("ja", "ru", "en"))
        assertEquals("ru", selectedLanguage(null, "ru-RU"))
        assertEquals("pt-br", selectedLanguage("PT_BR"))
        assertEquals("zh-tw", selectedLanguage("zh-Hant-TW"))
        assertEquals("en", selectedLanguage(null, "und"))
    }

    @Test
    fun neverPrefillUrlsOrDirectories() {
        assertEquals("", subtitleQuery("https://example.org/secret?token=abc"))
        assertEquals("Show S01E03", subtitleQuery("/Movies/Show.S01E03.1080p.mkv"))
    }

    @Test
    fun keepsIndividualFilesAndDropsDuplicates() {
        val response = """
            {"data":[{"attributes":{"language":"ru","files":[
            {"file_id":4,"file_name":"first.srt"},{"file_id":5},{"file_id":4}]}}]}
        """.trimIndent()
        assertEquals(listOf(OnlineFile(4, "first.srt"), OnlineFile(5)), subtitleResults(response))
        assertEquals(emptyList(), subtitleResults("""{"data":[]}"""))
    }

    @Test
    fun propagatesFilterFlagsToEveryFile() {
        val body = """
            {"data":[{"attributes":{"hearing_impaired":true,"machine_translated":false,
            "files":[{"file_id":1},{"file_id":2}]}}]}
        """.trimIndent()
        assertEquals(listOf(1L, 2L).map { OnlineFile(it, sdh = true, machine = false) }, subtitleResults(body))
    }
}

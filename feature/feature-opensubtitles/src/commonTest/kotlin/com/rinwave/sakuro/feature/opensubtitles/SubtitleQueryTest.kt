package com.rinwave.sakuro.feature.opensubtitles

import kotlin.test.Test
import kotlin.test.assertEquals

class SubtitleQueryTest {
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
}

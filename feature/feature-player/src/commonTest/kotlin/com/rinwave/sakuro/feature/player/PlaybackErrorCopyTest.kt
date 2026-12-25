package com.rinwave.sakuro.feature.player

import com.rinwave.sakuro.core.player.PlaybackError
import com.rinwave.sakuro.core.player.PlaybackErrorKind
import com.rinwave.sakuro.feature.player.resources.Res
import com.rinwave.sakuro.feature.player.resources.session_error_file_format_hint
import com.rinwave.sakuro.feature.player.resources.session_error_file_format_title
import com.rinwave.sakuro.feature.player.resources.session_error_format_hint
import com.rinwave.sakuro.feature.player.resources.session_error_format_title
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackErrorCopyTest {
    private val unsupported = PlaybackError(PlaybackErrorKind.UNSUPPORTED, "ERROR_CODE_PARSING_CONTAINER_MALFORMED")

    @Test
    fun brokenFileIsNotCalledALink() {
        val copy = failureCopy(unsupported, isLink = false)
        assertEquals(Res.string.session_error_file_format_title, copy.title)
        assertEquals(Res.string.session_error_file_format_hint, copy.hint)
    }

    @Test
    fun unsupportedLinkStillExplainsWhatALinkMustPointTo() {
        val copy = failureCopy(unsupported, isLink = true)
        assertEquals(Res.string.session_error_format_title, copy.title)
        assertEquals(Res.string.session_error_format_hint, copy.hint)
    }
}

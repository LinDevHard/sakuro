package com.rinwave.sakuro.engine.media3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExternalSubtitleIdTest {
    @Test
    fun `merged and original subtitle identifiers refer to the same file`() {
        val id = externalSubtitleId(1)
        assertEquals(id, externalSubtitleIdOf("2:$id"))
        assertEquals(id, externalSubtitleIdOf(id))
        assertNull(externalSubtitleIdOf("0:3"))
        assertNull(externalSubtitleIdOf(null))
    }
}

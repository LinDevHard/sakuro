package com.rinwave.sakuro.engine.media3

import com.rinwave.media3.usershader.ShaderDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ShaderDocumentCacheTest {
    private val parsed = mutableListOf<String>()
    private val cache = ShaderDocumentCache { source ->
        parsed += source
        ShaderDocument.EMPTY
    }

    @Test
    fun `a file is read again only when its version changes`() {
        cache.get("a", "1") { "first" }
        cache.get("a", "1") { error("read again") }
        cache.get("a", "2") { "second" }
        cache.get("b", "1") { "other" }

        assertEquals(listOf("first", "second", "other"), parsed)
    }

    @Test
    fun `a failed read is tried again`() {
        assertFailsWith<IllegalStateException> { cache.get("a") { error("no file") } }
        cache.get("a") { "now" }

        assertEquals(listOf("now"), parsed)
    }
}

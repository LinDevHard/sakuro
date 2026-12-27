package com.rinwave.sakuro.engine.media3

import com.rinwave.media3.usershader.ShaderDocument
import com.rinwave.media3.usershader.UserShaderParser

/**
 * Parsed shader files: a CNN or a LUT shader is hundreds of kilobytes of text, and every chain
 * rebuild needs it again. One entry per file, replaced when its version changes. Documents are
 * immutable, so chains share them. A file that fails to load is not remembered.
 */
internal class ShaderDocumentCache(private val parse: (String) -> ShaderDocument = UserShaderParser::parse) {

    private data class Entry(val version: String, val document: ShaderDocument)

    private val entries = HashMap<String, Entry>()

    @Synchronized
    fun get(key: String, version: String = "", read: () -> String): ShaderDocument {
        entries[key]?.takeIf { it.version == version }?.let { return it.document }
        return parse(read()).also { entries[key] = Entry(version, it) }
    }

    companion object {
        /** The player, the preset editor and the benchmark read the same files. */
        val shared = ShaderDocumentCache()
    }
}

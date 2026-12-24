package com.rinwave.sakuro.core.model

/** RFC 3986 percent-encoding over UTF-8; `+` is an ordinary character. */
object PercentEncoding {

    /** Encodes one path segment: a `/` inside a name becomes `%2F`. */
    fun encodeSegment(segment: String): String = buildString {
        segment.encodeToByteArray().forEach { byte ->
            val code = byte.toInt() and BYTE_MASK
            val char = code.toChar()
            if (code < ASCII_LIMIT && (char.isLetterOrDigit() || char in UNRESERVED)) {
                append(char)
            } else {
                append('%')
                append(code.toString(HEX_RADIX).uppercase().padStart(2, '0'))
            }
        }
    }

    /** Encodes every segment and keeps the separators. */
    fun encodePath(path: String): String = path.split('/').joinToString("/", transform = ::encodeSegment)

    /** Broken escapes are kept as written. */
    fun decode(text: String): String {
        if ('%' !in text) return text
        val bytes = ArrayList<Byte>(text.length)
        var i = 0
        while (i < text.length) {
            val escaped = if (text[i] == '%') escapeAt(text, i) else null
            if (escaped != null) {
                bytes += escaped
                i += ESCAPE_LENGTH
            } else {
                // A surrogate pair must be encoded together, so take the whole run up to the next '%'.
                val end = text.indexOf('%', i + 1).takeIf { it > 0 } ?: text.length
                bytes += text.substring(i, end).encodeToByteArray().asList()
                i = end
            }
        }
        return bytes.toByteArray().decodeToString()
    }

    private fun escapeAt(text: String, index: Int): Byte? {
        if (index + 2 > text.lastIndex) return null
        val high = text[index + 1].digitToIntOrNull(HEX_RADIX) ?: return null
        val low = text[index + 2].digitToIntOrNull(HEX_RADIX) ?: return null
        return (high * HEX_RADIX + low).toByte()
    }

    private const val UNRESERVED = "-._~"
    private const val HEX_RADIX = 16
    private const val ESCAPE_LENGTH = 3
    private const val BYTE_MASK = 0xFF
    private const val ASCII_LIMIT = 0x80
}

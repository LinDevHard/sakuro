package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.PercentEncoding
import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory

/** Reads a WebDAV `207 Multi-Status` answer to a folder's PROPFIND. */
internal object MultiStatusParser {

    fun parse(body: ByteArray, folder: String): List<NetworkEntry> {
        val handler = Handler(folder)
        try {
            SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
                .parse(ByteArrayInputStream(body), handler)
        } catch (error: SAXException) {
            throw RemoteMediaException(RemoteFailure.PROTOCOL, error)
        }
        return handler.entries
    }

    private class Handler(private val folder: String) : DefaultHandler() {
        val entries = mutableListOf<NetworkEntry>()

        private val text = StringBuilder()
        private var href = ""
        private var collection = false
        private var size = 0L
        private var modified = 0L

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            text.clear()
            if (uri != DAV) return
            when (localName) {
                "response" -> {
                    href = ""
                    collection = false
                    size = 0
                    modified = 0
                }
                "collection" -> collection = true
            }
        }

        override fun characters(chars: CharArray, start: Int, length: Int) {
            text.append(chars, start, length)
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            if (uri != DAV) return
            val value = text.toString().trim()
            when (localName) {
                // A response may nest further hrefs (locks, principals); the first one names the item.
                "href" -> if (href.isEmpty()) href = value
                "getcontentlength" -> value.toLongOrNull()?.let { size = it }
                "getlastmodified" -> modified = parseHttpDate(value)
                "response" -> addEntry()
            }
        }

        /** The folder itself is part of the answer; hidden files are left out as on the other protocols. */
        private fun addEntry() {
            val encodedPath = if ("://" in href) "/" + href.substringAfter("://").substringAfter('/', "") else href
            val path = PercentEncoding.decode(encodedPath).trimEnd('/')
            val name = path.substringAfterLast('/')
            if (name.isEmpty() || name.startsWith(".") || path == folder.trimEnd('/')) return
            entries += NetworkEntry(name, childPath(folder, name), collection, size, modified)
        }

        /** Never fetch what a document type declaration points at. */
        override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
    }

    private fun parseHttpDate(value: String): Long =
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("GMT") }
            .parse(value, ParsePosition(0))?.time ?: 0

    private const val DAV = "DAV:"
}

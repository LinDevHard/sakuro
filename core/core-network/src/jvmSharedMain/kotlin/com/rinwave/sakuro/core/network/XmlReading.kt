package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/** Collects element text. Answers come from the network, so nothing external is loaded and text is bounded. */
internal abstract class XmlHandler : DefaultHandler() {
    protected val text = StringBuilder()
    private var total = 0L

    override fun characters(chars: CharArray, start: Int, length: Int) {
        total += length
        // Nested entities can blow a small document up to gigabytes.
        if (total > MAX_TEXT) throw SAXException("Too much text")
        text.append(chars, start, length)
    }

    /** Never fetch what a document type declaration points at. */
    override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

    private companion object {
        const val MAX_TEXT = 32L * 1024 * 1024
    }
}

/** Without [namespaces] a prefix nobody declared, common in UPnP answers, is not an error. */
internal fun readXml(source: InputSource, handler: XmlHandler, namespaces: Boolean) {
    try {
        SAXParserFactory.newInstance().apply { isNamespaceAware = namespaces }.newSAXParser().parse(source, handler)
    } catch (error: SAXException) {
        throw RemoteMediaException(RemoteFailure.PROTOCOL, error)
    }
}

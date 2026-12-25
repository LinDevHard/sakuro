package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.RemoteFailure
import com.rinwave.sakuro.core.model.RemoteMediaException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader

/** A media server's ContentDirectory, taken from its device description. */
internal data class ContentDirectory(
    val udn: String,
    val serverName: String,
    val serviceType: String,
    val controlUrl: HttpUrl,
)

/** A folder or a media item as the server describes it. */
internal data class UpnpObject(
    val id: String,
    val title: String,
    val isContainer: Boolean,
    val date: String,
    val resources: List<UpnpResource>,
    val captions: List<UpnpCaption>,
)

/** One way to fetch an item; servers list the original next to converted versions. */
internal data class UpnpResource(
    val url: String,
    /** `<transport>:<network>:<MIME type>:<DLNA flags>` */
    val protocolInfo: String,
    val size: Long,
    val duration: String,
)

internal data class UpnpCaption(val url: String, val type: String)

internal data class BrowsePage(val objects: List<UpnpObject>, val returned: Int, val total: Int)

/** Matches elements by local name: servers disagree on prefixes and forget to declare them. */
private abstract class UpnpHandler : XmlHandler() {
    final override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
        text.clear()
        start(local(localName, qName), attributes)
    }

    final override fun endElement(uri: String, localName: String, qName: String) {
        end(local(localName, qName), text.toString().trim())
        text.clear()
    }

    abstract fun start(name: String, attributes: Attributes)
    abstract fun end(name: String, value: String)

    private fun local(localName: String, qName: String) = localName.ifEmpty { qName }.substringAfter(':')

    protected fun Attributes.named(name: String): String =
        (0 until length).firstOrNull { local(getLocalName(it).orEmpty(), getQName(it)) == name }
            ?.let(::getValue).orEmpty()
}

internal object DeviceDescription {

    /** The ContentDirectory of [udn]; a device may carry others, each with an ID of its own. */
    fun parse(body: ByteArray, location: HttpUrl, udn: String): ContentDirectory? {
        val handler = Handler()
        readXml(InputSource(ByteArrayInputStream(body)), handler, namespaces = false)
        val device = handler.devices.firstOrNull { it.udn == udn && it.controlUrl.isNotEmpty() } ?: return null
        val base = handler.base.toHttpUrlOrNull()?.takeIf { it.host == location.host } ?: location
        // Commands go only to the host the user chose.
        val control = base.resolve(device.controlUrl)?.takeIf { it.host == location.host } ?: return null
        return ContentDirectory(udn, device.name.ifEmpty { location.host }, device.serviceType, control)
    }

    private class Device(var udn: String = "", var name: String = "") {
        var serviceType = ""
        var controlUrl = ""
    }

    private class Handler : UpnpHandler() {
        val devices = mutableListOf<Device>()
        var base = ""

        private val open = ArrayDeque<Device>()
        private var serviceType = ""
        private var controlUrl = ""

        override fun start(name: String, attributes: Attributes) {
            when (name) {
                "device" -> open.addLast(Device().also { devices += it })
                "service" -> {
                    serviceType = ""
                    controlUrl = ""
                }
            }
        }

        override fun end(name: String, value: String) {
            val device = open.lastOrNull()
            when (name) {
                "URLBase" -> base = value
                "UDN" -> device?.udn = value
                "friendlyName" -> device?.name = value
                "serviceType" -> serviceType = value
                "controlURL" -> controlUrl = value
                "service" -> if (serviceType.startsWith(CONTENT_DIRECTORY)) {
                    device?.serviceType = serviceType
                    device?.controlUrl = controlUrl
                }
                "device" -> open.removeLastOrNull()
            }
        }
    }

    private const val CONTENT_DIRECTORY = "urn:schemas-upnp-org:service:ContentDirectory:"
}

internal object BrowseMessages {

    fun request(serviceType: String, objectId: String, start: Int, count: Int): String =
        """<?xml version="1.0" encoding="utf-8"?>""" +
            """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" """ +
            """s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body>""" +
            """<u:Browse xmlns:u="${escape(serviceType)}"><ObjectID>${escape(objectId)}</ObjectID>""" +
            "<BrowseFlag>BrowseDirectChildren</BrowseFlag><Filter>$FILTER</Filter>" +
            "<StartingIndex>$start</StartingIndex><RequestedCount>$count</RequestedCount>" +
            "<SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>"

    fun parse(body: ByteArray): BrowsePage {
        val envelope = Envelope()
        readXml(InputSource(ByteArrayInputStream(body)), envelope, namespaces = false)
        if (envelope.error.isNotEmpty()) {
            throw RemoteMediaException(
                if (envelope.error in NO_SUCH_OBJECT) RemoteFailure.NOT_FOUND else RemoteFailure.PROTOCOL,
            )
        }
        val result = envelope.result ?: throw RemoteMediaException(RemoteFailure.PROTOCOL)
        val objects = if (result.isEmpty()) emptyList() else parseDidl(result)
        return BrowsePage(objects, envelope.returned ?: objects.size, envelope.total ?: 0)
    }

    private fun parseDidl(didl: String): List<UpnpObject> {
        val handler = Didl()
        // Some servers forget to escape titles such as "Tom & Jerry".
        readXml(InputSource(StringReader(didl.replace(BARE_AMPERSAND, "&amp;"))), handler, namespaces = false)
        return handler.objects
    }

    private class Envelope : UpnpHandler() {
        var result: String? = null
        var returned: Int? = null
        var total: Int? = null
        var error = ""

        override fun start(name: String, attributes: Attributes) = Unit

        override fun end(name: String, value: String) {
            when (name) {
                "Result" -> result = value
                "NumberReturned" -> returned = value.toIntOrNull()
                "TotalMatches" -> total = value.toIntOrNull()
                "errorCode" -> error = value
                "Fault" -> error = error.ifEmpty { name }
            }
        }
    }

    private class Didl : UpnpHandler() {
        val objects = mutableListOf<UpnpObject>()

        private var id = ""
        private var title = ""
        private var date = ""
        private var info = ""
        private var size = 0L
        private var duration = ""
        private var captionType = ""
        private val resources = mutableListOf<UpnpResource>()
        private val captions = mutableListOf<UpnpCaption>()

        override fun start(name: String, attributes: Attributes) {
            when (name) {
                "container", "item" -> {
                    id = attributes.named("id")
                    title = ""
                    date = ""
                    resources.clear()
                    captions.clear()
                }
                "res" -> {
                    info = attributes.named("protocolInfo")
                    size = attributes.named("size").toLongOrNull() ?: 0
                    duration = attributes.named("duration")
                    val subtitle = attributes.named("subtitleFileUri")
                    if (subtitle.isNotEmpty()) captions += UpnpCaption(subtitle, attributes.named("subtitleFileType"))
                }
                "CaptionInfoEx", "CaptionInfo" -> captionType = attributes.named("type")
            }
        }

        override fun end(name: String, value: String) {
            when (name) {
                "title" -> title = value
                "date" -> date = value
                "res" -> if (value.isNotEmpty()) resources += UpnpResource(value, info, size, duration)
                "CaptionInfoEx", "CaptionInfo" -> if (value.isNotEmpty()) captions += UpnpCaption(value, captionType)
                "container", "item" ->
                    objects += UpnpObject(id, title, name == "container", date, resources.toList(), captions.toList())
            }
        }
    }

    private fun escape(value: String) =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Vendor fields such as captions are sent only when asked for by name. */
    private const val FILTER = "dc:title,dc:date,upnp:class,res,res@size,res@duration,res@protocolInfo," +
        "sec:CaptionInfoEx,sec:CaptionInfo,res@pv:subtitleFileUri,res@pv:subtitleFileType"
    private val NO_SUCH_OBJECT = setOf("701", "710")
    private val BARE_AMPERSAND = Regex("&(?!#\\d+;|#x[0-9a-fA-F]+;|\\w+;)")
}

package com.rinwave.sakuro.core.network

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** A UPnP object under the file name Sakuro gives it. */
internal data class UpnpFile(
    val name: String,
    /** The object to browse, for folders. */
    val containerId: String? = null,
    /** Where to read a video or subtitle from; may be relative to the control URL. */
    val url: String? = null,
    val size: Long = 0,
    val durationMs: Long = 0,
    val modifiedEpochMs: Long = 0,
) {
    fun toEntry(folder: String) =
        NetworkEntry(name, childPath(folder, name), containerId != null, size, modifiedEpochMs, durationMs)
}

/**
 * Titles as unique file names. Titles are free text: they repeat, contain slashes and mostly
 * lack the extension that tells the rest of the app what a file is.
 */
internal fun List<UpnpObject>.toFiles(): List<UpnpFile> {
    val taken = mutableSetOf<String>()
    fun unique(stem: String, suffix: String = ""): String =
        generateSequence(1) { it + 1 }
            .map { if (it == 1) stem + suffix else "$stem ($it)$suffix" }
            .first(taken::add)

    return flatMap { item ->
        val title = item.title.map { if (it == '/' || it.isISOControl()) '-' else it }.joinToString("")
            .trim().ifEmpty { item.id.replace('/', '-') }
        if (item.isContainer) {
            return@flatMap listOf(UpnpFile(unique(title), containerId = item.id))
        }
        val video = item.resources.bestVideo() ?: return@flatMap emptyList()
        val named = title.substringAfterLast('.', "").lowercase() in NetworkEntry.VIDEO_EXTENSIONS
        val stem = if (named) title.substringBeforeLast('.') else title
        val extension = if (named) title.substringAfterLast('.') else video.videoExtension()
        val name = unique(stem, ".$extension")
        val file = UpnpFile(
            name = name,
            url = video.url,
            size = video.size.coerceAtLeast(0),
            durationMs = parseDuration(video.duration),
            modifiedEpochMs = parseDate(item.date),
        )
        // Named after the video, so that they are matched to it like files on any other server.
        listOf(file) + item.subtitles().mapIndexed { index, subtitle ->
            val base = name.substringBeforeLast('.') + if (index == 0) "" else ".${index + 1}"
            UpnpFile(unique(base, ".${subtitle.type}"), url = subtitle.url)
        }
    }
}

private val UpnpResource.mimeType: String
    get() = protocolInfo.split(':').getOrElse(2) { "" }.substringBefore(';').trim().lowercase()

private val UpnpResource.isHttp: Boolean get() = protocolInfo.startsWith("http-get:")

/** A `DLNA.ORG_x` parameter of the fourth field. */
private fun UpnpResource.flag(name: String): String? =
    protocolInfo.split(':', limit = PROTOCOL_INFO_FIELDS).getOrNull(PROTOCOL_INFO_FIELDS - 1)
        ?.split(';')?.firstOrNull { it.startsWith("DLNA.ORG_$name=") }?.substringAfter('=')

/** The original file rather than a conversion, then one that allows seeking, then the server's order. */
private fun List<UpnpResource>.bestVideo(): UpnpResource? =
    filter { it.isHttp && it.mimeType.startsWith("video/") }.sortedWith(
        compareBy<UpnpResource> { it.flag("CI") == "1" }
            // The second digit stands for byte ranges.
            .thenBy { it.flag("OP")?.endsWith("0") == true },
    ).firstOrNull()

private fun UpnpResource.videoExtension(): String =
    extensionOf(url).takeIf { it in NetworkEntry.VIDEO_EXTENSIONS } ?: videoTypes[mimeType] ?: "mp4"

/** Every way servers announce subtitles, each file once. */
private fun UpnpObject.subtitles(): List<UpnpCaption> {
    val listed = resources.filter { it.isHttp && it.mimeType in subtitleTypes }.map { UpnpCaption(it.url, it.mimeType) }
    return (listed + captions).distinctBy { it.url }.mapNotNull { caption ->
        val type = caption.type.lowercase()
        val extension = listOf(subtitleTypes[type], type, extensionOf(caption.url))
            .firstOrNull { it in NetworkEntry.SUBTITLE_EXTENSIONS }
        extension?.let { caption.copy(type = it) }
    }
}

private fun extensionOf(url: String): String =
    url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()

/** `H+:MM:SS[.fraction]`; 0 when it is something else. */
internal fun parseDuration(value: String): Long {
    val parts = value.substringBefore('.').split(':').map { it.toLongOrNull() ?: return 0 }
    if (parts.size != 3 || parts.any { it < 0 }) return 0
    return parts.fold(0L) { total, part -> total * 60 + part } * 1_000
}

/** ISO 8601 with or without time and zone; 0 when it is something else. */
internal fun parseDate(value: String): Long {
    val parsers = listOf<(String) -> Long>(
        { OffsetDateTime.parse(it).toInstant().toEpochMilli() },
        { LocalDateTime.parse(it).toInstant(ZoneOffset.UTC).toEpochMilli() },
        { LocalDate.parse(it).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() },
    )
    return parsers.firstNotNullOfOrNull { parse ->
        try {
            parse(value)
        } catch (_: DateTimeException) {
            null
        }
    } ?: 0
}

private const val PROTOCOL_INFO_FIELDS = 4

private val videoTypes = mapOf(
    "video/x-matroska" to "mkv",
    "video/x-mkv" to "mkv",
    "video/matroska" to "mkv",
    "video/webm" to "webm",
    "video/avi" to "avi",
    "video/x-msvideo" to "avi",
    "video/x-divx" to "avi",
    "video/quicktime" to "mov",
    "video/mpeg" to "mpg",
    "video/mp2t" to "ts",
    "video/vnd.dlna.mpeg-tts" to "ts",
    "video/x-ms-wmv" to "wmv",
    "video/x-flv" to "flv",
    "video/3gpp" to "3gp",
    "video/ogg" to "ogv",
)

private val subtitleTypes = mapOf(
    "text/srt" to "srt",
    "text/x-srt" to "srt",
    "application/x-subrip" to "srt",
    "application/srt" to "srt",
    "text/vtt" to "vtt",
    "text/ssa" to "ssa",
    "text/x-ssa" to "ssa",
    "text/ass" to "ass",
    "text/x-ass" to "ass",
    "application/ttml+xml" to "ttml",
)

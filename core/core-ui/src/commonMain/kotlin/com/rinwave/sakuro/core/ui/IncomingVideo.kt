package com.rinwave.sakuro.core.ui

import com.rinwave.sakuro.core.model.StreamFormat
import com.rinwave.sakuro.core.model.StreamUrl

/** Validates external playback inputs before opening a provider or making a network request. */
fun incomingVideoUri(
    action: String?,
    mimeType: String?,
    data: String?,
    stream: String?,
    text: String? = null,
): String? {
    val type = normalizedMimeType(mimeType)
    if (type == "text/plain" && action in textActions) {
        return sharedWebLink(text.orEmpty())
    }

    val uri = when (action) {
        "android.intent.action.VIEW" -> data
        "android.intent.action.SEND" -> stream.takeIf { type != null }
        else -> null
    } ?: return null
    if (StreamUrl.isRemote(uri)) {
        return if (type.isVideo() || incomingStreamFormat(type) != null) parseWebLink(uri) else null
    }
    if (type != null && !type.isVideo()) return null
    return uri.takeIf { validUriCharacters(it) && (contentUri.matches(it) || fileUri.matches(it)) }
}

private fun String?.isVideo(): Boolean = this?.startsWith("video/") == true

private fun sharedWebLink(text: String): String? =
    webLink.findAll(text).singleOrNull()?.value?.let(::parseWebLink)

private fun parseWebLink(uri: String): String? {
    if (!StreamUrl.isRemote(uri) || !validUriCharacters(uri)) return null
    return (StreamUrl.parse(uri) as? StreamUrl.ParseResult.Valid)?.url?.value
}

private fun validUriCharacters(uri: String): Boolean =
    uri.none { it.isWhitespace() || it.isISOControl() } && !malformedEscape.containsMatchIn(uri)

private val contentUri = Regex("content://[^/?#]+(?:/[^\\s]*)?")
private val fileUri = Regex("file:///[^\\s]+")
private val malformedEscape = Regex("%(?![0-9a-fA-F]{2})")
private val webLink = Regex("""(?<![\w:/])https?://[^\s<>"\u0000-\u001f]+""", RegexOption.IGNORE_CASE)
private val textActions = setOf("android.intent.action.SEND", "android.intent.action.PROCESS_TEXT")
private fun normalizedMimeType(mimeType: String?): String? = mimeType?.substringBefore(';')?.trim()?.lowercase()

/** A sender can identify a manifest even when the shared URL has no extension. */
fun incomingStreamFormat(mimeType: String?): StreamFormat? = when (normalizedMimeType(mimeType)) {
    "application/vnd.apple.mpegurl", "application/x-mpegurl", "audio/mpegurl", "audio/x-mpegurl" -> StreamFormat.HLS
    "application/dash+xml" -> StreamFormat.DASH
    else -> null
}

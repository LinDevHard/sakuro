package com.rinwave.sakuro.core.network

import kotlinx.serialization.Serializable

enum class NetworkProtocol(val scheme: String, private val plainPort: Int, private val securePort: Int) {
    SMB("smb", 445, 445),
    WEBDAV("http", 80, 443),
    FTP("ftp", 21, 21),
    DLNA("dlna", 80, 80),
    ;

    /** SMB negotiates its own signing and encryption, and DLNA has none. */
    val supportsTls: Boolean get() = this == WEBDAV || this == FTP

    /** DLNA servers are found on the network and have neither an account nor a fixed address. */
    val isAddedByAddress: Boolean get() = this != DLNA

    fun defaultPort(secure: Boolean): Int = if (secure) securePort else plainPort
}

/** A saved server. The password is not here: it lives in [CredentialVault] under [id]. */
@Serializable
data class NetworkServer(
    val id: String,
    val name: String,
    val protocol: NetworkProtocol,
    val host: String,
    /** Null means the protocol's default. */
    val port: Int? = null,
    /** Folder the browser opens at, decoded; `/` for the top (the share list on SMB). */
    val rootPath: String = "/",
    /** Empty for guest/anonymous access. `DOMAIN\user` is understood on SMB. */
    val username: String = "",
    /** HTTPS for WebDAV, TLS for FTP. */
    val secure: Boolean = false,
    /** SHA-256 of a certificate the user chose to trust although no authority vouches for it. */
    val trustedCertificate: String? = null,
    /** Set for DLNA only: finds the server again after its address changed. */
    val device: UpnpDevice? = null,
) {
    val effectivePort: Int get() = port ?: protocol.defaultPort(secure)

    /** What to show when the user gave no name. */
    val displayName: String get() = name.ifBlank { host }
}

/** What stays the same about a UPnP device while its address and port may change. */
@Serializable
data class UpnpDevice(
    /** Unique device name, `uuid:...`. */
    val udn: String,
    /** Path and query of the device description. */
    val descriptionPath: String,
)

data class NetworkEntry(
    val name: String,
    /** Absolute, decoded path on the server. */
    val path: String,
    val isDirectory: Boolean,
    /** 0 when unknown. */
    val sizeBytes: Long = 0,
    /** 0 when unknown. */
    val modifiedEpochMs: Long = 0,
    /** 0 when unknown; only media servers tell. */
    val durationMs: Long = 0,
) {
    val extension: String get() = name.substringAfterLast('.', "").lowercase()
    val isVideo: Boolean get() = !isDirectory && extension in VIDEO_EXTENSIONS
    val isSubtitle: Boolean get() = !isDirectory && extension in SUBTITLE_EXTENSIONS

    internal companion object {
        val VIDEO_EXTENSIONS = setOf(
            "mkv", "mp4", "m4v", "webm", "mov", "avi", "ts", "m2ts", "mts", "3gp", "flv", "mpg", "mpeg", "ogv", "wmv",
        )
        val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "ttml")
    }
}

/** A server announced on the local network. */
data class DiscoveredServer(
    val name: String,
    val protocol: NetworkProtocol,
    val host: String,
    val port: Int,
    val secure: Boolean = false,
    /** Set for DLNA only. */
    val device: UpnpDevice? = null,
)

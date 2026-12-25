package com.rinwave.sakuro.core.model

/**
 * A file on a saved network server: `sakuro-net://<server id>/<path>`.
 *
 * It names the server by ID only, so playback history, pins and logs never hold a host,
 * user name or password, and editing a server keeps the progress of its videos.
 */
data class NetworkMediaUri(
    val serverId: String,
    /** Absolute, decoded path on the server, always starting with `/`. */
    val path: String,
) {
    val fileName: String get() = path.trimEnd('/').substringAfterLast('/')

    /** The folder that holds this file; `/` at the top. */
    val parentPath: String get() = path.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }

    override fun toString(): String = PREFIX + serverId + PercentEncoding.encodePath(path)

    companion object {
        const val SCHEME: String = "sakuro-net"
        private const val PREFIX = "$SCHEME://"

        fun matches(uri: String): Boolean = uri.startsWith(PREFIX)

        fun parse(uri: String): NetworkMediaUri? {
            if (!matches(uri)) return null
            val rest = uri.removePrefix(PREFIX)
            val serverId = rest.substringBefore('/')
            val path = rest.removePrefix(serverId)
            if (serverId.isEmpty() || path.length < 2) return null
            return NetworkMediaUri(serverId, PercentEncoding.decode(path))
        }
    }
}

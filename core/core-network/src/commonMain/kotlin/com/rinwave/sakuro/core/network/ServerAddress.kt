package com.rinwave.sakuro.core.network

import com.rinwave.sakuro.core.model.PercentEncoding

/**
 * What a typed or pasted address says about a server. Parts it does not mention are null, so
 * the form keeps what the user already chose.
 */
data class ServerAddress(
    val host: String,
    val protocol: NetworkProtocol? = null,
    val port: Int? = null,
    val path: String? = null,
    val username: String? = null,
    val secure: Boolean? = null,
) {
    companion object {
        private const val MAX_PORT = 65535

        /**
         * Accepts `nas.local`, `192.168.1.5:2121`, `smb://nas/Movies`, `\\nas\Movies`,
         * `https://cloud.example.com/remote.php/dav`. Returns null when there is no usable host.
         */
        fun parse(input: String): ServerAddress? {
            val text = input.trim().let { if (it.startsWith("\\\\")) "smb:" + it.replace('\\', '/') else it }
            val scheme = text.substringBefore("://", "").lowercase()
            val (protocol, secure) = when (scheme) {
                "" -> null to null
                "smb", "cifs" -> NetworkProtocol.SMB to false
                "http", "dav", "webdav" -> NetworkProtocol.WEBDAV to false
                "https", "davs", "webdavs" -> NetworkProtocol.WEBDAV to true
                "ftp" -> NetworkProtocol.FTP to false
                "ftps", "ftpes" -> NetworkProtocol.FTP to true
                else -> return null
            }
            val rest = if (scheme.isEmpty()) text else text.substringAfter("://")
            val authority = rest.substringBefore('/')
            val hostPort = authority.substringAfterLast('@')
            val host = hostOf(hostPort) ?: return null
            val port = portOf(hostPort) ?: return null
            val path = rest.removePrefix(authority).trimEnd('/')
            return ServerAddress(
                host = host,
                protocol = protocol,
                port = port.takeIf { it > 0 },
                path = PercentEncoding.decode(path).takeIf { it.isNotEmpty() },
                username = authority.substringBeforeLast('@', "").substringBefore(':')
                    .let(PercentEncoding::decode).takeIf { it.isNotEmpty() },
                secure = secure,
            )
        }

        private fun hostOf(hostPort: String): String? {
            val host = when {
                hostPort.startsWith("[") -> hostPort.substring(1).substringBefore(']')
                hostPort.count { it == ':' } > 1 -> hostPort // a bare IPv6 address
                else -> hostPort.substringBefore(':')
            }
            return host.takeIf { value -> value.isNotEmpty() && value.none { it.isWhitespace() || it in "?#\\" } }
        }

        /** 0 when no port is given, null when it is not a valid one. */
        private fun portOf(hostPort: String): Int? {
            val text = when {
                hostPort.startsWith("[") -> hostPort.substringAfter(']').removePrefix(":")
                hostPort.count { it == ':' } > 1 -> ""
                else -> hostPort.substringAfter(':', "")
            }
            if (text.isEmpty()) return 0
            return text.toIntOrNull()?.takeIf { it in 1..MAX_PORT }
        }
    }
}

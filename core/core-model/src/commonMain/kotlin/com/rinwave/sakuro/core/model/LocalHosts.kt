package com.rinwave.sakuro.core.model

/** Tells hosts on the local network from those on the internet, by the address alone. */
object LocalHosts {

    /** False for public addresses and full domain names, although those may point home as well. */
    fun matches(host: String): Boolean {
        val name = host.trim().removeSurrounding("[", "]").trimEnd('.').lowercase()
        return when {
            name.isEmpty() || name == "localhost" -> false
            ':' in name -> localIpv6.any { name.startsWith(it) }
            else -> ipv4(name)?.let(::isLocalIpv4) ?: ('.' !in name || localDomains.any { name.endsWith(it) })
        }
    }

    private fun ipv4(name: String): List<Int>? =
        name.split('.').map { it.toIntOrNull() ?: return null }.takeIf { it.size == IPV4_PARTS }

    /** The private, carrier-grade NAT and link-local blocks. */
    @Suppress("MagicNumber")
    private fun isLocalIpv4(parts: List<Int>): Boolean {
        val (first, second) = parts
        return first == 10 ||
            first == 172 && second in 16..31 ||
            first == 192 && second == 168 ||
            first == 100 && second in 64..127 ||
            first == 169 && second == 254
    }

    private const val IPV4_PARTS = 4
    private val localIpv6 = listOf("fc", "fd", "fe8", "fe9", "fea", "feb")
    private val localDomains = listOf(".local", ".lan", ".home", ".internal", ".home.arpa")
}

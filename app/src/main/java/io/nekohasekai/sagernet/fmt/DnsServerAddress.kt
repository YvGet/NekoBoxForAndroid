package io.nekohasekai.sagernet.fmt

import java.util.Locale

/**
 * Fields of a sing-box 1.12+ DNS server that can be derived from the legacy
 * address setting syntax still stored in existing NekoBox installations.
 */
internal data class SingBoxDnsServer(
    val type: String,
    val server: String? = null,
    val port: Int? = null,
    val path: String? = null,
)

internal fun parseDnsServerAddress(address: String): SingBoxDnsServer {
    val raw = address.trim()
    require(raw.isNotEmpty()) { "empty DNS server address" }
    if (raw == "local" || raw == "fakeip") {
        return SingBoxDnsServer(raw)
    }

    val schemeDelimiter = raw.indexOf("://")
    val scheme: String
    val rest: String
    if (schemeDelimiter >= 0) {
        scheme = raw.substring(0, schemeDelimiter).lowercase(Locale.ROOT)
        rest = raw.substring(schemeDelimiter + 3)
    } else {
        scheme = "udp"
        rest = raw
    }
    val type = when (scheme) {
        "udp", "tcp", "tls", "quic", "https", "h3" -> scheme
        else -> throw IllegalArgumentException("Unsupported DNS server scheme: $scheme")
    }

    val pathDelimiter = rest.indexOf('/')
    val authority = if (pathDelimiter >= 0) rest.substring(0, pathDelimiter) else rest
    val path = if (pathDelimiter >= 0) rest.substring(pathDelimiter) else ""
    val (host, port) = parseDnsAuthority(authority)

    val defaultPort = when (type) {
        "https", "h3" -> 443
        "tls", "quic" -> 853
        else -> 53
    }
    val explicitPort = port?.takeIf { it != defaultPort }
    val explicitPath = path.takeIf {
        (type == "https" || type == "h3") && it.isNotEmpty() && it != "/dns-query"
    }
    return SingBoxDnsServer(type, host, explicitPort, explicitPath)
}

private fun parseDnsAuthority(authority: String): Pair<String, Int?> {
    val value = authority.substringAfterLast('@')
    if (value.startsWith("[")) {
        val end = value.indexOf(']')
        require(end > 1) { "Invalid DNS server address: $authority" }
        val host = value.substring(1, end)
        val tail = value.substring(end + 1)
        if (tail.isEmpty()) return host to null
        require(tail.startsWith(":")) { "Invalid DNS server address: $authority" }
        val port = tail.substring(1).toIntOrNull()
        require(port != null && port in 1..65535) { "Invalid DNS server port: $authority" }
        return host to port
    }
    return when (val colons = value.count { it == ':' }) {
        0 -> {
            require(value.isNotBlank()) { "Invalid DNS server address: $authority" }
            value to null
        }

        1 -> {
            val host = value.substringBeforeLast(':')
            require(host.isNotBlank()) { "Invalid DNS server address: $authority" }
            val port = value.substringAfterLast(':').toIntOrNull()
            require(port != null && port in 1..65535) { "Invalid DNS server port: $authority" }
            host to port
        }

        else -> value to null // bare IPv6 address without brackets
    }
}

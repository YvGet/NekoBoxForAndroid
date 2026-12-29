package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.IPv6Mode
import io.nekohasekai.sagernet.bg.VpnService
import moe.matsuri.nb4a.SingBoxOptions.DNSServerOptions
import moe.matsuri.nb4a.SingBoxOptions.DomainResolveOptions
import moe.matsuri.nb4a.SingBoxOptions.Rule_DefaultOptions
import moe.matsuri.nb4a.SingBoxOptions.User

// Pure pieces of buildConfig(). They live here so the sing-box 1.14
// configuration migration can be pinned by plain JVM unit tests.

// Explicit snapshot of every global setting buildConfig() reads. The
// production entry point captures DataStore once; tests inject a value
// instead of depending on Android preferences. Keeping the snapshot in
// this file preserves the no-DataStore rule below.
data class ConfigBuildSettings(
    val isVpn: Boolean,
    val allowAccess: Boolean,
    val remoteDns: String,
    val directDns: String,
    val enableDnsRouting: Boolean,
    val enableFakeDns: Boolean,
    val trafficSniffing: Int,
    val ipv6Mode: Int,
    val logLevel: Int,
    val tunImplementation: Int,
    val mtu: Int,
    val mixedPort: Int,
    val localProxyAuth: Boolean,
    val localProxyUser: String,
    val localProxyPassword: String,
    val bypassLanInCore: Boolean,
    val resolveDestination: Boolean,
    val globalCustomConfig: String,
    val remoteDomainStrategy: String,
    val directDomainStrategy: String,
    val serverDomainStrategy: String,
)

internal fun parseDnsList(raw: String): List<String> = raw.split("\n")
    .mapNotNull { dns -> dns.trim().takeIf { it.isNotBlank() && !it.startsWith("#") } }

internal fun configLogLevel(level: Int): String = when (level) {
    0 -> "panic"
    1 -> "warn"
    2 -> "info"
    3 -> "debug"
    4 -> "trace"
    else -> "info"
}

internal fun autoDnsDomainStrategy(configured: String, ipv6Mode: Int): String {
    if (configured.isNotEmpty()) return configured
    return when (ipv6Mode) {
        IPv6Mode.DISABLE -> "ipv4_only"
        IPv6Mode.ENABLE -> "prefer_ipv4"
        IPv6Mode.PREFER -> "prefer_ipv6"
        IPv6Mode.ONLY -> "ipv6_only"
        else -> ""
    }
}

internal fun resolveInboundStrategy(resolveDestination: Boolean, ipv6Mode: Int): String {
    return when {
        !resolveDestination -> ""
        ipv6Mode == IPv6Mode.DISABLE -> "ipv4_only"
        ipv6Mode == IPv6Mode.PREFER -> "prefer_ipv6"
        ipv6Mode == IPv6Mode.ONLY -> "ipv6_only"
        else -> "prefer_ipv4"
    }
}

internal fun buildDnsServerOptions(
    address: String,
    tag: String,
    resolver: DomainResolveOptions? = null,
): DNSServerOptions {
    val parsed = parseDnsServerAddress(address)
    return DNSServerOptions().apply {
        type = parsed.type
        this.tag = tag
        parsed.server?.let { server = it }
        parsed.port?.let { server_port = it }
        parsed.path?.let { path = it }
        if (resolver != null) domain_resolver = resolver
    }
}

internal fun buildInboundActionRules(
    inboundTags: List<String>,
    needSniff: Boolean,
    resolveStrategy: String,
): List<Rule_DefaultOptions> = buildList {
    // Users see sniff first and resolve second; this is also the order produced
    // by the old add(0, sniff) after add(0, resolve) sequence.
    if (needSniff) add(Rule_DefaultOptions().apply {
        inbound = inboundTags
        action = "sniff"
    })
    if (resolveStrategy.isNotEmpty()) add(Rule_DefaultOptions().apply {
        inbound = inboundTags
        action = "resolve"
        strategy = resolveStrategy
    })
}

// The mixed inbound is reachable by every app on the device through the
// loopback interface, so unauthenticated access lets third-party apps bypass
// per-app VPN rules and learn the exit IP. When auth is enabled the inbound
// requires these credentials for both SOCKS5 and HTTP proxy requests.
internal fun buildMixedInboundUsers(
    authEnabled: Boolean,
    username: String,
    password: String,
): MutableList<User>? {
    if (!authEnabled) return null
    return mutableListOf(User().apply {
        this.username = username
        this.password = password
    })
}

internal fun buildTunAddresses(ipv6Mode: Int): List<String> {
    val tunAddress = mutableListOf<String>()
    if (ipv6Mode != IPv6Mode.ONLY) {
        tunAddress += VpnService.PRIVATE_VLAN4_CLIENT + "/28"
    }
    if (ipv6Mode != IPv6Mode.DISABLE) {
        tunAddress += VpnService.PRIVATE_VLAN6_CLIENT + "/126"
    }
    return tunAddress
}

// Selector group pieces. Tag allocation, the skip-vs-fail decision for
// unsupported (stored plugin) profiles and the selector outbound itself
// are pure so they can be pinned without a database or Android runtime.

internal class SelectorNameAllocator {
    private val used = ArrayList<String>()

    fun allocate(name_: String): String {
        var name = name_
        var count = 0
        while (used.contains(name)) {
            count++
            name = "$name_-$count"
        }
        used.add(name)
        return name
    }
}

// A stored plugin profile inside a selector group is skipped so the rest
// of the group still connects; the selected profile itself must fail
// loudly instead of silently rerouting to another node.
internal fun shouldSkipUnsupportedSelectorProfile(
    profileId: Long,
    selectedId: Long,
): Boolean = profileId != selectedId

internal fun buildSelectorOutbound(
    tag: String,
    tagMap: Map<Long, String>,
    selectedId: Long,
): moe.matsuri.nb4a.SingBoxOptions.Outbound_SelectorOptions {
    return moe.matsuri.nb4a.SingBoxOptions.Outbound_SelectorOptions().apply {
        type = "selector"
        this.tag = tag
        default_ = tagMap[selectedId]
        outbounds = tagMap.values.toList()
    }
}

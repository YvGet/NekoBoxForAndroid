package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.IPv6Mode
import io.nekohasekai.sagernet.bg.VpnService
import moe.matsuri.nb4a.SingBoxOptions.DNSServerOptions
import moe.matsuri.nb4a.SingBoxOptions.DomainResolveOptions
import moe.matsuri.nb4a.SingBoxOptions.Rule_DefaultOptions
import moe.matsuri.nb4a.SingBoxOptions.User

// Pure pieces of buildConfig(). They live here so the sing-box 1.14
// configuration migration can be pinned by plain JVM unit tests.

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

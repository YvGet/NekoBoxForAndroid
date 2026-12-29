package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.IPv6Mode
import moe.matsuri.nb4a.SingBoxOptions.DomainResolveOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigBuilderPartsTest {

    @Test
    fun typedDnsServersDoNotEmitDetour() {
        val local = buildDnsServerOptions("local", "dns-local")
        assertEquals("local", local.type)
        assertNull(local.detour)
        assertFalse(local.asMap().containsKey("detour"))

        val direct = buildDnsServerOptions("223.5.5.5", "dns-direct")
        assertEquals("udp", direct.type)
        assertEquals("223.5.5.5", direct.server)
        assertNull(direct.detour)
        assertFalse(direct.asMap().containsKey("detour"))

        val doh = buildDnsServerOptions("https://dns.alidns.com/dns-query", "dns-direct")
        assertEquals("https", doh.type)
        assertEquals("dns.alidns.com", doh.server)
        assertNull(doh.path) // the default /dns-query path is omitted

        val remote = buildDnsServerOptions("https://dns.google/custom-query", "dns-remote")
        assertEquals("https", remote.type)
        assertEquals("dns.google", remote.server)
        assertEquals("/custom-query", remote.path)
        assertNull(remote.detour)
        assertFalse(remote.asMap().containsKey("detour"))
    }

    @Test
    fun dnsServerKeepsParsedPortAndResolverObject() {
        val resolver = DomainResolveOptions().apply { server = "dns-local" }
        val server = buildDnsServerOptions("tls://1.1.1.1:8853", "dns-direct", resolver)

        assertEquals("tls", server.type)
        assertEquals("1.1.1.1", server.server)
        assertEquals(8853, server.server_port)
        assertEquals("dns-local", server.domain_resolver.server)
        assertNull(server.detour)
    }

    @Test
    fun fakeIpMarkerStaysTyped() {
        val fakeIp = buildDnsServerOptions("fakeip", "dns-fake")
        assertEquals("fakeip", fakeIp.type)
        assertNull(fakeIp.server)
        assertNull(fakeIp.detour)
    }

    @Test
    fun sniffAndResolveActionsUseSingBox14RouteFields() {
        val rules = buildInboundActionRules(
            inboundTags = listOf("tun-in", "mixed-in"),
            needSniff = true,
            resolveStrategy = "prefer_ipv4",
        )
        assertEquals(2, rules.size)

        val sniff = rules[0].asMap()
        assertEquals(listOf("tun-in", "mixed-in"), sniff["inbound"])
        assertEquals("sniff", sniff["action"])
        assertFalse(sniff.containsKey("outbound"))

        val resolve = rules[1].asMap()
        assertEquals(listOf("tun-in", "mixed-in"), resolve["inbound"])
        assertEquals("resolve", resolve["action"])
        assertEquals("prefer_ipv4", resolve["strategy"])
        assertFalse(resolve.containsKey("outbound"))
    }

    @Test
    fun inboundActionRulesAreOmittedWhenDisabled() {
        assertTrue(buildInboundActionRules(listOf("tun-in"), needSniff = false, resolveStrategy = "").isEmpty())

        val sniffOnly = buildInboundActionRules(listOf("tun-in"), needSniff = true, resolveStrategy = "")
        assertEquals(1, sniffOnly.size)
        assertEquals("sniff", sniffOnly.single().action)

        val resolveOnly = buildInboundActionRules(listOf("mixed-in"), needSniff = false, resolveStrategy = "ipv4_only")
        assertEquals(1, resolveOnly.size)
        assertEquals("resolve", resolveOnly.single().action)
        assertEquals("ipv4_only", resolveOnly.single().strategy)
    }

    @Test
    fun mixedInboundUsersFollowAuthSetting() {
        assertNull(buildMixedInboundUsers(false, "nekobox", "secret"))

        val users = buildMixedInboundUsers(true, "nekobox", "secret")
        assertEquals(1, users?.size)
        assertEquals("nekobox", users?.single()?.username)
        assertEquals("secret", users?.single()?.password)
    }

    @Test
    fun tunAddressesFollowIpv6Mode() {
        assertEquals(listOf("172.19.0.1/28"), buildTunAddresses(IPv6Mode.DISABLE))
        assertEquals(
            listOf("172.19.0.1/28", "fdfe:dcba:9876::1/126"),
            buildTunAddresses(IPv6Mode.PREFER),
        )
        assertEquals(listOf("fdfe:dcba:9876::1/126"), buildTunAddresses(IPv6Mode.ONLY))
    }

    @Test
    fun selectorNamesAreDeduplicatedInOrder() {
        val allocator = SelectorNameAllocator()
        assertEquals("Node", allocator.allocate("Node"))
        assertEquals("Other", allocator.allocate("Other"))
        assertEquals("Node-1", allocator.allocate("Node"))
        assertEquals("Node-2", allocator.allocate("Node"))
        // A literal name colliding with a generated suffix is renamed too.
        assertEquals("Node-1-1", allocator.allocate("Node-1"))
    }

    @Test
    fun unsupportedSelectorProfileSkipsUnlessSelected() {
        // Non-selected stored plugin profile: skip, group still connects.
        assertTrue(shouldSkipUnsupportedSelectorProfile(profileId = 2L, selectedId = 1L))
        // Selected plugin profile: must fail loudly, never silently reroute.
        assertFalse(shouldSkipUnsupportedSelectorProfile(profileId = 1L, selectedId = 1L))
    }

    @Test
    fun selectorOutboundDefaultsToSelectedAndListsBuiltTagsOnly() {
        // tagMap only holds successfully built profiles; a skipped plugin
        // profile (id 2) never reaches it and must not appear outbound.
        val selector = buildSelectorOutbound(
            tag = "proxy",
            tagMap = linkedMapOf(1L to "Node", 3L to "Node-1"),
            selectedId = 3L,
        )
        assertEquals("selector", selector.type)
        assertEquals("proxy", selector.tag)
        assertEquals("Node-1", selector.default_)
        assertEquals(listOf("Node", "Node-1"), selector.outbounds)

        val map = selector.asMap()
        assertEquals("Node-1", map["default"])
        assertEquals(listOf("Node", "Node-1"), map["outbounds"])
    }

    @Test
    fun selectorOutboundWithoutSelectedTagHasNoDefault() {
        val selector = buildSelectorOutbound("proxy", mapOf(1L to "Node"), selectedId = 99L)
        assertNull(selector.default_)
        assertEquals(listOf("Node"), selector.outbounds)
    }
}

package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.IPv6Mode
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.database.RuleEntity
import io.nekohasekai.sagernet.fmt.internal.ChainBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import moe.matsuri.nb4a.proxy.config.ConfigBean
import moe.matsuri.nb4a.utils.JavaUtil.gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins buildConfig() against an injected ConfigBuildData snapshot: the
 * selector group, route-rule outbounds, chains and front/landing proxies
 * must come from the snapshot alone, with no database or Android runtime.
 */
class ConfigBuildDataTest {

    private fun settings() = ConfigBuildSettings(
        isVpn = true,
        allowAccess = false,
        remoteDns = "https://dns.google/dns-query",
        directDns = "https://223.5.5.5/dns-query",
        enableDnsRouting = true,
        enableFakeDns = false,
        trafficSniffing = 1,
        ipv6Mode = IPv6Mode.ENABLE,
        logLevel = 2,
        tunImplementation = 0,
        mtu = 9000,
        mixedPort = 2080,
        localProxyAuth = true,
        localProxyUser = "nekobox",
        localProxyPassword = "secret",
        bypassLanInCore = true,
        resolveDestination = false,
        globalCustomConfig = "",
        remoteDomainStrategy = "",
        directDomainStrategy = "",
        serverDomainStrategy = "",
    )

    private fun socks(id: Long, groupId: Long, name: String, address: String) = ProxyEntity(
        id = id,
        groupId = groupId,
        type = ProxyEntity.TYPE_SOCKS,
        socksBean = SOCKSBean().apply {
            this.name = name
            serverAddress = address
            serverPort = 1080
            initializeDefaultValues()
        },
    )

    @Suppress("UNCHECKED_CAST")
    private fun parse(config: String): Map<String, Any?> =
        gson.fromJson(config, Map::class.java) as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun outboundsByTag(config: String): Map<String, Map<String, Any?>> {
        val outbounds = parse(config)["outbounds"] as List<Map<String, Any?>>
        return outbounds.associateBy { it["tag"] as String }
    }

    @Test
    fun selectorAndRuleOutboundComeFromInjectedData() {
        val group = ProxyGroup(id = 10, name = "group", isSelector = true)
        val alpha = socks(1, 10, "Alpha", "alpha.example")
        val beta = socks(2, 10, "Beta", "beta.example")
        val other = socks(3, 20, "Other", "other.example")
        val rule = RuleEntity(
            id = 100,
            name = "rule",
            enabled = true,
            domains = "example.com",
            outbound = 3,
        )
        val data = ConfigBuildData(
            group = group,
            groupsById = mapOf(10L to group),
            profilesById = mapOf(1L to alpha, 2L to beta, 3L to other),
            rules = listOf(rule),
            extraProxies = mapOf(3L to other),
            selectorProfiles = listOf(alpha, beta),
            buildSelector = true,
        )

        val result = buildConfig(alpha, injectedSettings = settings(), injectedData = data)
        val outbounds = outboundsByTag(result.config)

        assertEquals(10L, result.selectorGroupId)
        val selector = outbounds.getValue(TAG_PROXY)
        assertEquals("selector", selector["type"])
        assertEquals("Alpha", selector["default"])
        assertEquals(listOf("Alpha", "Beta"), selector["outbounds"])
        assertEquals("alpha.example", outbounds.getValue("Alpha")["server"])
        assertEquals("beta.example", outbounds.getValue("Beta")["server"])
        // Route-rule outbound profile is built and referenced by tag. In
        // selector mode buildChain names every chain head by display name,
        // including route-rule outbounds (pre-existing behaviour), so the
        // tag is "Other", not the global "g-3" form.
        assertEquals("Other", result.profileTagMap[3L])
        assertEquals("other.example", outbounds.getValue("Other")["server"])
        @Suppress("UNCHECKED_CAST")
        val routeRules = (parse(result.config)["route"] as Map<String, Any?>)["rules"]
            as List<Map<String, Any?>>
        assertTrue(routeRules.any { it["outbound"] == "Other" })
    }

    @Test
    fun chainFrontAndLandingComeFromInjectedData() {
        val group = ProxyGroup(id = 10, name = "group", frontProxy = 4, landingProxy = 5)
        val first = socks(2, 10, "First", "first.example")
        val second = socks(3, 10, "Second", "second.example")
        val front = socks(4, 10, "Front", "front.example")
        val landing = socks(5, 10, "Landing", "landing.example")
        val chain = ProxyEntity(
            id = 1,
            groupId = 10,
            type = ProxyEntity.TYPE_CHAIN,
            chainBean = ChainBean().apply {
                name = "Chain"
                proxies = mutableListOf(2L, 3L)
                initializeDefaultValues()
            },
        )
        val data = ConfigBuildData(
            group = group,
            groupsById = mapOf(10L to group),
            profilesById = mapOf(
                1L to chain, 2L to first, 3L to second, 4L to front, 5L to landing,
            ),
            rules = listOf(),
            extraProxies = mapOf(),
            selectorProfiles = listOf(),
            buildSelector = false,
        )

        val result = buildConfig(chain, injectedSettings = settings(), injectedData = data)
        val outbounds = outboundsByTag(result.config)

        // Landing first, then the reversed chain members, front last; each
        // hop detours to the next, exactly as the database-backed build did.
        assertEquals("landing.example", outbounds.getValue(TAG_PROXY)["server"])
        assertEquals("c-0-3", outbounds.getValue(TAG_PROXY)["detour"])
        assertEquals("second.example", outbounds.getValue("c-0-3")["server"])
        assertEquals("c-0-2", outbounds.getValue("c-0-3")["detour"])
        assertEquals("first.example", outbounds.getValue("c-0-2")["server"])
        assertEquals("g-4", outbounds.getValue("c-0-2")["detour"])
        assertEquals("front.example", outbounds.getValue("g-4")["server"])
    }

    @Test
    fun missingChainMemberIsSkippedFromInjectedData() {
        val group = ProxyGroup(id = 10, name = "group")
        val only = socks(2, 10, "Only", "only.example")
        val chain = ProxyEntity(
            id = 1,
            groupId = 10,
            type = ProxyEntity.TYPE_CHAIN,
            chainBean = ChainBean().apply {
                name = "Chain"
                proxies = mutableListOf(2L, 99L)
                initializeDefaultValues()
            },
        )
        val data = ConfigBuildData(
            group = group,
            groupsById = mapOf(10L to group),
            profilesById = mapOf(1L to chain, 2L to only),
            rules = listOf(),
            extraProxies = mapOf(),
            selectorProfiles = listOf(),
            buildSelector = false,
        )

        val result = buildConfig(chain, injectedSettings = settings(), injectedData = data)
        val outbounds = outboundsByTag(result.config)
        assertEquals("only.example", outbounds.getValue(TAG_PROXY)["server"])
    }

    @Test
    fun typeConfigPassthroughIgnoresInjectedData() {
        val profile = ProxyEntity(
            id = 7,
            groupId = 10,
            type = ProxyEntity.TYPE_CONFIG,
            configBean = ConfigBean().apply {
                type = 0
                config = "{\"log\":{\"level\":\"info\"}}"
                initializeDefaultValues()
            },
        )
        val data = ConfigBuildData(
            group = null,
            groupsById = mapOf(),
            profilesById = mapOf(),
            rules = listOf(),
            extraProxies = mapOf(),
            selectorProfiles = listOf(),
            buildSelector = false,
        )

        val result = buildConfig(profile, injectedSettings = settings(), injectedData = data)
        assertEquals("{\"log\":{\"level\":\"info\"}}", result.config)
        assertEquals(-1L, result.selectorGroupId)
    }
}

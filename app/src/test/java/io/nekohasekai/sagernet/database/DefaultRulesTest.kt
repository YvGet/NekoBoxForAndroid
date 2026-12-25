package io.nekohasekai.sagernet.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultRulesTest {

    @Test
    fun chinaBypassRulesAreEnabledByDefault() {
        val specs = ProfileManager.defaultRuleSpecs(isChinaLocale = true)
        val enabled = specs.filter { it.enabled }

        // Play Store proxy rule first, then domain/IP bypass: order matters,
        // googleapis.cn must win over geosite:cn.
        assertEquals(
            listOf("googleapis.cn", "geosite:cn"),
            enabled.map { it.domains }.filter { it.isNotEmpty() },
        )
        assertEquals(listOf("geoip:cn"), enabled.map { it.ip }.filter { it.isNotEmpty() })
        assertEquals(0L, enabled.first { it.domains == "googleapis.cn" }.outbound)
        assertTrue(enabled.filter { it.domains == "geosite:cn" || it.ip == "geoip:cn" }
            .all { it.outbound == -1L })
    }

    @Test
    fun blockRulesStayOptIn() {
        val specs = ProfileManager.defaultRuleSpecs(isChinaLocale = true)
        val block = specs.filter { it.outbound == -2L }
        assertEquals(2, block.size)
        assertTrue(block.none { it.enabled })
    }

    @Test
    fun nonChinaLocaleAlsoBypassesIranAndRussia() {
        val specs = ProfileManager.defaultRuleSpecs(isChinaLocale = false)
        val enabledDomains = specs.filter { it.enabled }.map { it.domains }
        val enabledIps = specs.filter { it.enabled }.map { it.ip }
        assertTrue("geosite:ir" in enabledDomains)
        assertTrue("geosite:ru" in enabledDomains)
        assertTrue("geoip:ir" in enabledIps)
        assertTrue("geoip:ru" in enabledIps)
        assertFalse(specs.any { it.enabled && it.outbound == -2L })
    }
}

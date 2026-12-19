package io.nekohasekai.sagernet.fmt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DnsServerAddressTest {

    @Test
    fun parsesHttpsAddressWithDefaultPath() {
        assertEquals(
            SingBoxDnsServer("https", "dns.google", null, null),
            parseDnsServerAddress("https://dns.google/dns-query"),
        )
    }

    @Test
    fun parsesHttpsAddressWithPortAndCustomPath() {
        assertEquals(
            SingBoxDnsServer("https", "dns.example", 8443, "/custom-query"),
            parseDnsServerAddress("https://dns.example:8443/custom-query"),
        )
    }

    @Test
    fun parsesTlsQuicTcpAndH3Schemes() {
        assertEquals(SingBoxDnsServer("tls", "1.1.1.1", null, null), parseDnsServerAddress("tls://1.1.1.1"))
        assertEquals(SingBoxDnsServer("quic", "1.1.1.1", 8853, null), parseDnsServerAddress("quic://1.1.1.1:8853"))
        assertEquals(SingBoxDnsServer("tcp", "1.1.1.1", 5353, null), parseDnsServerAddress("tcp://1.1.1.1:5353"))
        assertEquals(SingBoxDnsServer("h3", "dns.google", null, null), parseDnsServerAddress("h3://dns.google"))
    }

    @Test
    fun parsesBareAddressesAsUdp() {
        assertEquals(SingBoxDnsServer("udp", "223.5.5.5", null, null), parseDnsServerAddress("223.5.5.5"))
        assertEquals(SingBoxDnsServer("udp", "dns.example", 5353, null), parseDnsServerAddress("dns.example:5353"))
    }

    @Test
    fun parsesBracketedIpv6Addresses() {
        assertEquals(SingBoxDnsServer("tls", "2001:db8::1", null, null), parseDnsServerAddress("tls://[2001:db8::1]"))
        assertEquals(SingBoxDnsServer("udp", "2001:db8::1", 5353, null), parseDnsServerAddress("[2001:db8::1]:5353"))
        assertEquals(SingBoxDnsServer("udp", "2001:db8::1", null, null), parseDnsServerAddress("2001:db8::1"))
    }

    @Test
    fun parsesSpecialServerTypes() {
        assertEquals(SingBoxDnsServer("local"), parseDnsServerAddress("local"))
        assertEquals(SingBoxDnsServer("fakeip"), parseDnsServerAddress("fakeip"))
    }

    @Test
    fun rejectsUnsupportedSchemes() {
        assertThrows(IllegalArgumentException::class.java) {
            parseDnsServerAddress("rcode://success")
        }
    }
}

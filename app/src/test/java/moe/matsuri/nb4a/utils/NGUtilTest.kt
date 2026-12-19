package moe.matsuri.nb4a.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NGUtilTest {

    @Test
    fun recognizesIpv4Addresses() {
        assertTrue(NGUtil.isIpv4Address("0.0.0.0"))
        assertTrue(NGUtil.isIpv4Address("192.168.1.1"))
        assertTrue(NGUtil.isIpv4Address("255.255.255.255"))
        assertFalse(NGUtil.isIpv4Address("256.1.1.1"))
        assertFalse(NGUtil.isIpv4Address("1.2.3"))
        assertFalse(NGUtil.isIpv4Address("1.2.3.4.5"))
    }

    @Test
    fun recognizesIpv6AddressesIncludingBrackets() {
        assertTrue(NGUtil.isIpv6Address("::"))
        assertTrue(NGUtil.isIpv6Address("::1"))
        assertTrue(NGUtil.isIpv6Address("2001:db8::1"))
        assertTrue(NGUtil.isIpv6Address("[2001:db8::1]"))
        assertFalse(NGUtil.isIpv6Address("2001:db8::1::2"))
        assertFalse(NGUtil.isIpv6Address("example.com"))
    }

    @Test
    fun isIpAddressAcceptsMixedNotationsAndCidrSuffixes() {
        assertTrue(NGUtil.isIpAddress("192.168.1.1"))
        assertTrue(NGUtil.isIpAddress("192.168.1.1/24"))
        assertTrue(NGUtil.isIpAddress("192.168.1.1:1080"))
        assertTrue(NGUtil.isIpAddress("2001:db8::1"))
        assertTrue(NGUtil.isIpAddress("[2001:db8::1]:443"))
        assertTrue(NGUtil.isIpAddress("2001:db8::/32"))
        assertTrue(NGUtil.isIpAddress("::ffff:192.168.1.1"))
        assertTrue(NGUtil.isIpAddress("[::ffff:192.168.1.1]:80"))
        assertFalse(NGUtil.isIpAddress(""))
        assertFalse(NGUtil.isIpAddress("example.com"))
    }

    @Test
    fun pureIpAddressRejectsPortsAndHostnames() {
        assertTrue(NGUtil.isPureIpAddress("192.168.1.1"))
        assertTrue(NGUtil.isPureIpAddress("[2001:db8::1]"))
        assertFalse(NGUtil.isPureIpAddress("192.168.1.1:1080"))
        assertFalse(NGUtil.isPureIpAddress("example.com"))
    }
}

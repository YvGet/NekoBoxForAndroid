package io.nekohasekai.sagernet.ktx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetsKtTest {

    @Test
    fun ipv6HostsAreWrappedAndUnwrapped() {
        assertEquals("2001:db8::1", "[2001:db8::1]".unwrapIPV6Host())
        assertEquals("2001:db8::1", "[[2001:db8::1]]".unwrapIPV6Host())
        assertEquals("[2001:db8::1]", "2001:db8::1".wrapIPV6Host())
        assertEquals("[2001:db8::1]", "[2001:db8::1]".wrapIPV6Host())
        assertEquals("example.com", "example.com".wrapIPV6Host())
    }

    @Test
    fun ipAddressChecksAcceptBareAddressesOnly() {
        assertTrue("192.168.1.1".isIpAddress())
        assertTrue("2001:db8::1".isIpAddress())
        assertTrue("2001:db8::1".isIpAddressV6())
        assertFalse("192.168.1.1".isIpAddressV6())
        assertFalse("192.168.1.1:1080".isIpAddress())
        assertFalse("not-an-ip".isIpAddress())
    }
}

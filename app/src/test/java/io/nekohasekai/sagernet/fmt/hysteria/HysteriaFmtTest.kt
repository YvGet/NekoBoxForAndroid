package io.nekohasekai.sagernet.fmt.hysteria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HysteriaFmtTest {

    @Test
    fun detectsPortRangesAndLists() {
        assertTrue(isMultiPort("example.com:443-8443"))
        assertTrue(isMultiPort("example.com:443,8443"))
        assertFalse(isMultiPort("example.com:443"))
        assertFalse(isMultiPort("443"))
    }

    @Test
    fun extractsFirstPortFromCommonFormats() {
        assertEquals(8443, getFirstPort("8443"))
        assertEquals(443, getFirstPort("not-a-port"))
        assertEquals(443, getFirstPort("443,8443"))
        assertEquals(443, getFirstPort("443:8443"))
    }
}

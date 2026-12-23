package moe.matsuri.nb4a

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformInterfaceFilterTest {

    @Test
    fun ownTun_isFiltered() {
        // Our tun: TRANSPORT_VPN present, NOT_VPN absent.
        assertTrue(
            PlatformInterfaceFilter.isVpnNetwork(
                hasVpnTransport = true, hasNotVpnCapability = false
            )
        )
    }

    @Test
    fun vpnTransportAlone_isFiltered() {
        assertTrue(
            PlatformInterfaceFilter.isVpnNetwork(
                hasVpnTransport = true, hasNotVpnCapability = true
            )
        )
    }

    @Test
    fun missingNotVpnAlone_isFiltered() {
        assertTrue(
            PlatformInterfaceFilter.isVpnNetwork(
                hasVpnTransport = false, hasNotVpnCapability = false
            )
        )
    }

    @Test
    fun physicalNetwork_isKept() {
        assertFalse(
            PlatformInterfaceFilter.isVpnNetwork(
                hasVpnTransport = false, hasNotVpnCapability = true
            )
        )
    }
}

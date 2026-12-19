package io.nekohasekai.sagernet.fmt.wireguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WireGuardFmtTest {

    @Test
    fun buildsWireGuardEndpointWithPeerFields() {
        val bean = WireGuardBean().apply {
            initializeDefaultValues()
            serverAddress = "vpn.example"
            serverPort = 51820
            localAddress = "172.16.0.2/32\nfd00::2/128"
            privateKey = "private-key"
            peerPublicKey = "public-key"
            peerPreSharedKey = "pre-shared-key"
            mtu = 1408
            reserved = "AQID"
        }

        val map = buildSingBoxEndpointWireguardBean(bean).asMap()

        assertEquals("wireguard", map["type"])
        assertEquals(listOf("172.16.0.2/32", "fd00::2/128"), map["address"])
        assertEquals("private-key", map["private_key"])
        assertEquals(1408, (map["mtu"] as Number).toInt())
        assertFalse(map.containsKey("server"))

        val peer = (map["peers"] as List<*>).single() as Map<*, *>
        assertEquals("vpn.example", peer["address"])
        assertEquals(51820, (peer["port"] as Number).toInt())
        assertEquals("public-key", peer["public_key"])
        assertEquals("pre-shared-key", peer["pre_shared_key"])
        assertEquals(listOf("0.0.0.0/0", "::/0"), peer["allowed_ips"])
        assertEquals("AQID", peer["reserved"])
    }
}

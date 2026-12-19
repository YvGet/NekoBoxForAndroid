package io.nekohasekai.sagernet.fmt.v2ray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class V2RayFmtTest {

    @Test
    fun vmessAutoSecurityDoesNotDowngradeToZeroOverTls() {
        val bean = VMessBean().apply {
            initializeDefaultValues()
            security = "tls"
            encryption = "auto"
        }
        assertEquals("aes-128-gcm", vmessSecurity(bean))
    }

    @Test
    fun vmessAutoSecurityIsKeptWithoutTls() {
        val bean = VMessBean().apply {
            initializeDefaultValues()
            security = "none"
            encryption = "auto"
        }
        assertEquals("auto", vmessSecurity(bean))
    }

    @Test
    fun vmessExplicitSecurityIsKept() {
        val bean = VMessBean().apply {
            initializeDefaultValues()
            security = "tls"
            encryption = "chacha20-poly1305"
        }
        assertEquals("chacha20-poly1305", vmessSecurity(bean))
    }

    @Test
    fun vmessTlsOutboundEmitsAes128Gcm() {
        val bean = VMessBean().apply {
            serverAddress = "example.com"
            serverPort = 443
            uuid = "11111111-1111-1111-1111-111111111111"
            security = "tls"
            encryption = "auto"
            sni = "example.com"
            // Short-circuits DataStore.globalAllowInsecure in JVM unit tests.
            allowInsecure = true
            type = "ws"
            host = "example.com"
            path = "/ws"
            utlsFingerprint = "chrome"
            alpn = "http/1.1"
        }
        bean.initializeDefaultValues()

        val map = buildSingBoxOutboundStandardV2RayBean(bean).asMap()
        assertEquals("vmess", map["type"])
        assertEquals("aes-128-gcm", map["security"])
        assertEquals("example.com", map["server"])

        val tls = map["tls"] as Map<*, *>
        assertEquals(true, tls["enabled"])
        assertEquals("example.com", tls["server_name"])
        val transport = map["transport"] as Map<*, *>
        assertEquals("ws", transport["type"])
        assertEquals("/ws", transport["path"])
    }

    @Test
    fun vlessUsesVlessOutboundAndFlow() {
        val bean = VMessBean().apply {
            serverAddress = "example.com"
            serverPort = 443
            uuid = "11111111-1111-1111-1111-111111111111"
            alterId = -1
            encryption = "xtls-rprx-vision"
            security = "none"
            type = "tcp"
        }
        bean.initializeDefaultValues()

        val map = buildSingBoxOutboundStandardV2RayBean(bean).asMap()
        assertEquals("vless", map["type"])
        assertEquals("xtls-rprx-vision", map["flow"])
        assertFalse(map.containsKey("security"))
    }
}

package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import io.nekohasekai.sagernet.fmt.trojan.TrojanBean
import io.nekohasekai.sagernet.fmt.wireguard.WireGuardBean
import io.nekohasekai.sagernet.ktx.byteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Compatibility guard for the Kryo-based profile serialization stored in
 * proxy_entities / assets. Any field addition, removal or reordering in a
 * bean's serialize()/deserialize() pair must show up here explicitly.
 */
class SerializationCompatTest {

    private fun <T : Serializable> roundTrip(bean: T, fresh: () -> T): T {
        val bytes = KryoConverters.serialize(bean)
        return KryoConverters.deserialize(fresh(), bytes)
    }

    @Test
    fun shadowsocksRoundTrip() {
        val bean = ShadowsocksBean().apply {
            serverAddress = "ss.example.com"
            serverPort = 8388
            name = "ss-node"
            customOutboundJson = ""
            customConfigJson = ""
            method = "chacha20-ietf-poly1305"
            password = "ss-password"
            plugin = "obfs-local"
            sUoT = true
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { ShadowsocksBean() }
        assertEquals("ss.example.com", back.serverAddress)
        assertEquals(8388, back.serverPort.toInt())
        assertEquals("ss-node", back.name)
        assertEquals("chacha20-ietf-poly1305", back.method)
        assertEquals("ss-password", back.password)
        assertEquals("obfs-local", back.plugin)
        assertTrue(back.sUoT)
        assertEquals(bean, back)
    }

    @Test
    fun socksRoundTrip() {
        val bean = SOCKSBean().apply {
            serverAddress = "192.0.2.10"
            serverPort = 1080
            name = "socks-node"
            protocol = 2
            sUoT = true
            username = "user"
            password = "pass"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { SOCKSBean() }
        assertEquals("192.0.2.10", back.serverAddress)
        assertEquals(1080, back.serverPort.toInt())
        assertEquals("socks-node", back.name)
        assertEquals(2, back.protocol.toInt())
        assertTrue(back.sUoT)
        assertEquals("user", back.username)
        assertEquals("pass", back.password)
        assertEquals(bean, back)
    }

    @Test
    fun wireGuardRoundTrip() {
        val bean = WireGuardBean().apply {
            serverAddress = "wg.example.com"
            serverPort = 51820
            name = "wg-node"
            localAddress = "10.0.0.2/32"
            privateKey = "private-key"
            peerPublicKey = "peer-public-key"
            peerPreSharedKey = "psk"
            mtu = 1280
            reserved = "1,2,3"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { WireGuardBean() }
        assertEquals("wg.example.com", back.serverAddress)
        assertEquals(51820, back.serverPort.toInt())
        assertEquals("wg-node", back.name)
        assertEquals("10.0.0.2/32", back.localAddress)
        assertEquals("private-key", back.privateKey)
        assertEquals("peer-public-key", back.peerPublicKey)
        assertEquals("psk", back.peerPreSharedKey)
        assertEquals(1280, back.mtu.toInt())
        assertEquals("1,2,3", back.reserved)
        assertEquals(bean, back)
    }

    @Test
    fun trojanRoundTrip() {
        val bean = TrojanBean().apply {
            serverAddress = "trojan.example.com"
            serverPort = 443
            name = "trojan-node"
            uuid = "11111111-2222-3333-4444-555555555555"
            password = "trojan-password"
            security = "tls"
            sni = "sni.example.com"
            alpn = "h2,http/1.1"
            allowInsecure = true
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { TrojanBean() }
        assertEquals("trojan.example.com", back.serverAddress)
        assertEquals(443, back.serverPort.toInt())
        assertEquals("trojan-node", back.name)
        assertEquals("11111111-2222-3333-4444-555555555555", back.uuid)
        assertEquals("trojan-password", back.password)
        assertEquals("tls", back.security)
        assertEquals("sni.example.com", back.sni)
        assertEquals("h2,http/1.1", back.alpn)
        assertTrue(back.allowInsecure)
        assertEquals(bean, back)
    }

    @Test
    fun trojanLegacyV1StillDecodes() {
        // Layout written by the v1 TrojanBean.deserialize branch: no uuid,
        // no AbstractBean trailing fields (name/custom jsons are absent).
        val out = ByteArrayOutputStream()
        val buffer = out.byteBuffer()
        buffer.writeInt(1)
        buffer.writeString("legacy.example.com")
        buffer.writeInt(443)
        buffer.writeString("legacy-password")
        buffer.writeString("tls")
        buffer.writeString("legacy-sni.example.com")
        buffer.writeString("h2")
        buffer.writeBoolean(true)
        buffer.flush()
        buffer.close()

        val back = KryoConverters.deserialize(TrojanBean(), out.toByteArray())
        assertEquals("legacy.example.com", back.serverAddress)
        assertEquals(443, back.serverPort.toInt())
        assertEquals("legacy-password", back.password)
        assertEquals("tls", back.security)
        assertEquals("legacy-sni.example.com", back.sni)
        assertEquals("h2", back.alpn)
        assertTrue(back.allowInsecure)
        // initializeDefaultValues fills what the legacy layout never stored
        assertEquals("", back.name)
        assertEquals("", back.customOutboundJson)
        assertFalse(back.password.isNullOrEmpty())
    }

    @Test
    fun proxyEntityRoundTrip() {
        val ss = ShadowsocksBean().apply {
            serverAddress = "entity.example.com"
            serverPort = 8388
            name = "entity-node"
            method = "aes-256-gcm"
            password = "entity-password"
            plugin = ""
            sUoT = false
            initializeDefaultValues()
        }
        val entity = ProxyEntity(
            id = 7L,
            groupId = 3L,
            type = ProxyEntity.TYPE_SS,
            userOrder = 5L,
            tx = 11L,
            rx = 22L,
            status = 1,
            ping = 33,
            uuid = "entity-uuid",
            error = null,
            ssBean = ss,
        )
        val back = KryoConverters.deserialize(ProxyEntity(), KryoConverters.serialize(entity))
        assertEquals(7L, back.id)
        assertEquals(3L, back.groupId)
        assertEquals(ProxyEntity.TYPE_SS, back.type)
        assertEquals(5L, back.userOrder)
        assertEquals(11L, back.tx)
        assertEquals(22L, back.rx)
        assertEquals(1, back.status)
        assertEquals(33, back.ping)
        assertEquals("entity-uuid", back.uuid)
        val backBean = back.ssBean!!
        assertEquals("entity.example.com", backBean.serverAddress)
        assertEquals(8388, backBean.serverPort.toInt())
        assertEquals("entity-node", backBean.name)
        assertEquals("aes-256-gcm", backBean.method)
        assertEquals("entity-password", backBean.password)
    }
}

package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.fmt.http.HttpBean
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.internal.ChainBean
import io.nekohasekai.sagernet.fmt.mieru.MieruBean
import io.nekohasekai.sagernet.fmt.naive.NaiveBean
import io.nekohasekai.sagernet.fmt.ssh.SSHBean
import io.nekohasekai.sagernet.fmt.trojan_go.TrojanGoBean
import io.nekohasekai.sagernet.fmt.tuic.TuicBean
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import io.nekohasekai.sagernet.ktx.byteBuffer
import moe.matsuri.nb4a.proxy.anytls.AnyTLSBean
import moe.matsuri.nb4a.proxy.config.ConfigBean
import moe.matsuri.nb4a.proxy.neko.NekoBean
import moe.matsuri.nb4a.proxy.shadowtls.ShadowTLSBean
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Kryo serialization compatibility guard for the remaining profile beans.
 *
 * The bytes produced by [KryoConverters.serialize] are stored in proxy_entities
 * and in exported backups. Any field addition, removal, reordering or version
 * bump in a bean's serialize()/deserialize() pair must show up here explicitly.
 */
class SerializationCompatBeansTest {

    private fun <T : Serializable> roundTrip(bean: T, fresh: () -> T): T {
        val bytes = KryoConverters.serialize(bean)
        return KryoConverters.deserialize(fresh(), bytes)
    }

    @Test
    fun vmessRoundTrip() {
        val bean = VMessBean().apply {
            serverAddress = "vmess.example.com"
            serverPort = 443
            name = "vmess-node"
            uuid = "11111111-2222-3333-4444-555555555555"
            encryption = "auto"
            alterId = 0
            type = "ws"
            host = "cdn.example.com"
            path = "/ws"
            security = "tls"
            sni = "sni.example.com"
            alpn = "h2,http/1.1"
            certificates = "CERT"
            allowInsecure = true
            utlsFingerprint = "chrome"
            realityPubKey = ""
            realityShortId = ""
            enableECH = false
            echConfig = ""
            packetEncoding = 2
            enableMux = true
            muxPadding = true
            muxType = 1
            muxConcurrency = 8
            wsMaxEarlyData = 2048
            earlyDataHeaderName = "Sec-WebSocket-Protocol"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { VMessBean() }
        assertEquals("vmess.example.com", back.serverAddress)
        assertEquals(443, back.serverPort.toInt())
        assertEquals("vmess-node", back.name)
        assertEquals("11111111-2222-3333-4444-555555555555", back.uuid)
        assertEquals("auto", back.encryption)
        assertEquals(0, back.alterId.toInt())
        assertEquals("ws", back.type)
        assertEquals("cdn.example.com", back.host)
        assertEquals("/ws", back.path)
        assertEquals("tls", back.security)
        assertEquals("sni.example.com", back.sni)
        assertEquals("h2,http/1.1", back.alpn)
        assertEquals("CERT", back.certificates)
        assertTrue(back.allowInsecure)
        assertEquals("chrome", back.utlsFingerprint)
        assertEquals(2, back.packetEncoding.toInt())
        assertTrue(back.enableMux)
        assertTrue(back.muxPadding)
        assertEquals(1, back.muxType.toInt())
        assertEquals(8, back.muxConcurrency.toInt())
        assertEquals(2048, back.wsMaxEarlyData.toInt())
        assertEquals("Sec-WebSocket-Protocol", back.earlyDataHeaderName)
        assertFalse(back.isVLESS)
        assertEquals(bean, back)
    }

    @Test
    fun vlessRoundTrip() {
        val bean = VMessBean().apply {
            serverAddress = "vless.example.com"
            serverPort = 443
            name = "vless-node"
            uuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
            alterId = -1
            encryption = "xtls-rprx-vision"
            type = "tcp"
            security = "tls"
            sni = "vless.example.com"
            alpn = "h2"
            allowInsecure = false
            utlsFingerprint = "firefox"
            realityPubKey = "pub-key"
            realityShortId = "abcd"
            enableECH = true
            echConfig = "ech-config"
            packetEncoding = 1
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { VMessBean() }
        assertEquals(-1, back.alterId.toInt())
        assertEquals("xtls-rprx-vision", back.encryption)
        assertEquals("pub-key", back.realityPubKey)
        assertEquals("abcd", back.realityShortId)
        assertTrue(back.enableECH)
        assertEquals("ech-config", back.echConfig)
        assertEquals("tcp", back.type)
        assertTrue(back.isVLESS)
        assertEquals(bean, back)
    }

    @Test
    fun v2rayLegacyV1StillDecodes() {
        // Version 1 layout: no echConfig string (only when ECH enabled), no mux block.
        val out = ByteArrayOutputStream()
        val buffer = out.byteBuffer()
        buffer.writeInt(1) // StandardV2RayBean version
        buffer.writeString("legacy-vmess.example.com")
        buffer.writeInt(443)
        buffer.writeString("legacy-uuid")
        buffer.writeString("auto")
        buffer.writeInt(0) // alterId
        buffer.writeString("tcp")
        buffer.writeString("none")
        buffer.writeBoolean(false) // enableECH
        buffer.writeInt(0) // packetEncoding
        // AbstractBean tail: extra version, name, custom jsons
        buffer.writeInt(1)
        buffer.writeString("legacy-vmess")
        buffer.writeString("")
        buffer.writeString("")
        buffer.flush()
        buffer.close()

        val back = KryoConverters.deserialize(VMessBean(), out.toByteArray())
        assertEquals("legacy-vmess.example.com", back.serverAddress)
        assertEquals(443, back.serverPort.toInt())
        assertEquals("legacy-uuid", back.uuid)
        assertEquals("auto", back.encryption)
        assertEquals(0, back.alterId.toInt())
        assertEquals("tcp", back.type)
        assertEquals("none", back.security)
        assertEquals("legacy-vmess", back.name)
        // initializeDefaultValues fills what the legacy layout never stored
        assertFalse(back.enableMux)
        assertEquals(1, back.muxConcurrency.toInt())
    }

    @Test
    fun httpRoundTrip() {
        val bean = HttpBean().apply {
            serverAddress = "http.example.com"
            serverPort = 8080
            name = "http-node"
            type = "tcp"
            security = "tls"
            sni = "http.example.com"
            username = "user"
            password = "pass"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { HttpBean() }
        assertEquals("http.example.com", back.serverAddress)
        assertEquals(8080, back.serverPort.toInt())
        assertEquals("http-node", back.name)
        assertEquals("user", back.username)
        assertEquals("pass", back.password)
        assertEquals("tls", back.security)
        assertEquals(bean, back)
    }

    @Test
    fun hysteriaV2RoundTrip() {
        val bean = HysteriaBean().apply {
            serverAddress = "hy.example.com"
            serverPort = 443
            name = "hy2-node"
            protocolVersion = 2
            serverPorts = "443,8443"
            authPayload = "auth-payload"
            authPayloadType = 1
            protocol = 0
            obfuscation = "obfs"
            sni = "hy.example.com"
            alpn = "h3"
            caText = "CA"
            uploadMbps = 10
            downloadMbps = 50
            allowInsecure = true
            streamReceiveWindow = 0
            connectionReceiveWindow = 0
            disableMtuDiscovery = false
            hopInterval = 15
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { HysteriaBean() }
        assertEquals("hy.example.com", back.serverAddress)
        assertEquals("hy2-node", back.name)
        assertEquals(2, back.protocolVersion.toInt())
        assertEquals("443,8443", back.serverPorts)
        assertEquals("auth-payload", back.authPayload)
        assertEquals(1, back.authPayloadType.toInt())
        assertEquals(0, back.protocol.toInt())
        assertEquals("obfs", back.obfuscation)
        assertEquals("hy.example.com", back.sni)
        assertEquals("h3", back.alpn)
        assertEquals("CA", back.caText)
        assertEquals(10, back.uploadMbps.toInt())
        assertEquals(50, back.downloadMbps.toInt())
        assertTrue(back.allowInsecure)
        assertEquals(15, back.hopInterval.toInt())
        assertEquals(bean, back)
    }

    @Test
    fun hysteriaLegacyV2StillDecodes() {
        // Version 2 layout: no protocolVersion, no protocol, no hopInterval,
        // no serverPorts (derived from serverPort on load).
        val out = ByteArrayOutputStream()
        val buffer = out.byteBuffer()
        buffer.writeInt(2) // HysteriaBean version
        buffer.writeString("legacy-hy.example.com")
        buffer.writeInt(443)
        buffer.writeInt(0) // authPayloadType
        buffer.writeString("")
        buffer.writeString("") // obfuscation
        buffer.writeString("legacy-hy.example.com") // sni
        buffer.writeString("h3") // alpn (version >= 2)
        buffer.writeInt(10) // uploadMbps
        buffer.writeInt(50) // downloadMbps
        buffer.writeBoolean(false) // allowInsecure
        buffer.writeString("") // caText (version >= 1)
        buffer.writeInt(0) // streamReceiveWindow
        buffer.writeInt(0) // connectionReceiveWindow
        buffer.writeBoolean(false) // disableMtuDiscovery
        buffer.writeInt(1) // AbstractBean extra version
        buffer.writeString("legacy-hy")
        buffer.writeString("")
        buffer.writeString("")
        buffer.flush()
        buffer.close()

        val back = KryoConverters.deserialize(HysteriaBean(), out.toByteArray())
        assertEquals("legacy-hy.example.com", back.serverAddress)
        assertEquals(443, back.serverPort.toInt())
        assertEquals("legacy-hy", back.name)
        assertEquals(1, back.protocolVersion.toInt())
        assertEquals("443", back.serverPorts)
        assertEquals("h3", back.alpn)
        assertEquals(10, back.uploadMbps.toInt())
        assertEquals(50, back.downloadMbps.toInt())
        assertEquals(0, back.protocol.toInt())
        assertEquals(10, back.hopInterval.toInt())
    }

    @Test
    fun tuicRoundTrip() {
        val bean = TuicBean().apply {
            serverAddress = "tuic.example.com"
            serverPort = 443
            name = "tuic-node"
            token = "token"
            caText = "CA"
            udpRelayMode = "native"
            congestionController = "bbr"
            alpn = "h3"
            disableSNI = true
            reduceRTT = true
            mtu = 1400
            sni = "tuic.example.com"
            fastConnect = true
            allowInsecure = true
            customJSON = "{}"
            protocolVersion = 5
            uuid = "tuic-uuid"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { TuicBean() }
        assertEquals("tuic.example.com", back.serverAddress)
        assertEquals("tuic-node", back.name)
        assertEquals("token", back.token)
        assertEquals("CA", back.caText)
        assertEquals("native", back.udpRelayMode)
        assertEquals("bbr", back.congestionController)
        assertEquals("h3", back.alpn)
        assertTrue(back.disableSNI)
        assertTrue(back.reduceRTT)
        assertEquals(1400, back.mtu.toInt())
        assertEquals("tuic.example.com", back.sni)
        assertTrue(back.fastConnect)
        assertTrue(back.allowInsecure)
        assertEquals("{}", back.customJSON)
        assertEquals(5, back.protocolVersion.toInt())
        assertEquals("tuic-uuid", back.uuid)
        assertEquals(bean, back)
    }

    @Test
    fun tuicLegacyV1StillDecodes() {
        // Version 1 layout: no customJSON/protocolVersion/uuid -> protocolVersion 4.
        val out = ByteArrayOutputStream()
        val buffer = out.byteBuffer()
        buffer.writeInt(1) // TuicBean version
        buffer.writeString("legacy-tuic.example.com")
        buffer.writeInt(443)
        buffer.writeString("legacy-token")
        buffer.writeString("") // caText
        buffer.writeString("native") // udpRelayMode
        buffer.writeString("cubic") // congestionController
        buffer.writeString("h3") // alpn
        buffer.writeBoolean(false) // disableSNI
        buffer.writeBoolean(true) // reduceRTT
        buffer.writeInt(1400) // mtu
        buffer.writeString("legacy-tuic.example.com") // sni
        buffer.writeBoolean(true) // fastConnect (version >= 1)
        buffer.writeBoolean(false) // allowInsecure (version >= 1)
        buffer.writeInt(1) // AbstractBean extra version
        buffer.writeString("legacy-tuic")
        buffer.writeString("")
        buffer.writeString("")
        buffer.flush()
        buffer.close()

        val back = KryoConverters.deserialize(TuicBean(), out.toByteArray())
        assertEquals("legacy-tuic.example.com", back.serverAddress)
        assertEquals("legacy-tuic", back.name)
        assertEquals("legacy-token", back.token)
        assertEquals("h3", back.alpn)
        assertTrue(back.reduceRTT)
        assertTrue(back.fastConnect)
        assertEquals(4, back.protocolVersion.toInt())
        assertEquals("", back.uuid)
    }

    @Test
    fun sshPasswordRoundTrip() {
        val bean = SSHBean().apply {
            serverAddress = "ssh.example.com"
            serverPort = 22
            name = "ssh-node"
            username = "ubuntu"
            authType = SSHBean.AUTH_TYPE_PASSWORD
            password = "ssh-password"
            publicKey = "ssh-rsa AAAA"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { SSHBean() }
        assertEquals("ssh.example.com", back.serverAddress)
        assertEquals(22, back.serverPort.toInt())
        assertEquals("ssh-node", back.name)
        assertEquals("ubuntu", back.username)
        assertEquals(SSHBean.AUTH_TYPE_PASSWORD, back.authType.toInt())
        assertEquals("ssh-password", back.password)
        assertEquals("ssh-rsa AAAA", back.publicKey)
        assertEquals(bean, back)
    }

    @Test
    fun sshPrivateKeyRoundTrip() {
        val bean = SSHBean().apply {
            serverAddress = "ssh.example.com"
            serverPort = 2222
            name = "ssh-key-node"
            username = "root"
            authType = SSHBean.AUTH_TYPE_PRIVATE_KEY
            privateKey = "-----BEGIN OPENSSH PRIVATE KEY-----"
            privateKeyPassphrase = "passphrase"
            publicKey = "ssh-ed25519 AAAA"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { SSHBean() }
        assertEquals("ssh-key-node", back.name)
        assertEquals(SSHBean.AUTH_TYPE_PRIVATE_KEY, back.authType.toInt())
        assertEquals("-----BEGIN OPENSSH PRIVATE KEY-----", back.privateKey)
        assertEquals("passphrase", back.privateKeyPassphrase)
        assertEquals("ssh-ed25519 AAAA", back.publicKey)
        assertEquals(bean, back)
    }

    @Test
    fun chainRoundTrip() {
        val bean = ChainBean().apply {
            name = "chain-node"
            proxies = mutableListOf(1L, 2L, 3L)
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { ChainBean() }
        assertEquals("chain-node", back.name)
        assertEquals(listOf(1L, 2L, 3L), back.proxies)
        assertEquals(bean, back)
    }

    @Test
    fun shadowTlsRoundTrip() {
        val bean = ShadowTLSBean().apply {
            serverAddress = "shadow.example.com"
            serverPort = 443
            name = "shadow-node"
            uuid = "shadow-uuid"
            type = "tcp"
            security = "tls"
            sni = "shadow.example.com"
            alpn = "h2"
            utlsFingerprint = "chrome"
            version = 3
            password = "shadow-password"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { ShadowTLSBean() }
        assertEquals("shadow.example.com", back.serverAddress)
        assertEquals("shadow-node", back.name)
        assertEquals("shadow-uuid", back.uuid)
        assertEquals("tls", back.security)
        assertEquals("shadow.example.com", back.sni)
        assertEquals(3, back.version.toInt())
        assertEquals("shadow-password", back.password)
        assertEquals(bean, back)
    }

    @Test
    fun anyTlsRoundTrip() {
        val bean = AnyTLSBean().apply {
            serverAddress = "anytls.example.com"
            serverPort = 443
            name = "anytls-node"
            password = "anytls-password"
            sni = "anytls.example.com"
            alpn = "h2"
            certificates = "CERT"
            utlsFingerprint = "chrome"
            allowInsecure = true
            echConfig = "ech"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { AnyTLSBean() }
        assertEquals("anytls.example.com", back.serverAddress)
        assertEquals(443, back.serverPort.toInt())
        assertEquals("anytls-node", back.name)
        assertEquals("anytls-password", back.password)
        assertEquals("anytls.example.com", back.sni)
        assertEquals("h2", back.alpn)
        assertEquals("CERT", back.certificates)
        assertEquals("chrome", back.utlsFingerprint)
        assertTrue(back.allowInsecure)
        assertEquals("ech", back.echConfig)
        assertEquals(bean, back)
    }

    @Test
    fun mieruTcpRoundTrip() {
        val bean = MieruBean().apply {
            serverAddress = "mieru.example.com"
            serverPort = 8964
            name = "mieru-tcp"
            protocol = "TCP"
            username = "user"
            password = "pass"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { MieruBean() }
        assertEquals("mieru.example.com", back.serverAddress)
        assertEquals("mieru-tcp", back.name)
        assertEquals("TCP", back.protocol)
        assertEquals("user", back.username)
        assertEquals("pass", back.password)
        assertEquals(1400, back.mtu.toInt())
        assertEquals(bean, back)
    }

    @Test
    fun mieruUdpRoundTrip() {
        val bean = MieruBean().apply {
            serverAddress = "mieru.example.com"
            serverPort = 8964
            name = "mieru-udp"
            protocol = "UDP"
            username = "user"
            password = "pass"
            mtu = 1280
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { MieruBean() }
        assertEquals("UDP", back.protocol)
        assertEquals(1280, back.mtu.toInt())
        assertEquals(bean, back)
    }

    @Test
    fun naiveRoundTrip() {
        val bean = NaiveBean().apply {
            serverAddress = "naive.example.com"
            serverPort = 443
            name = "naive-node"
            proto = "https"
            username = "user"
            password = "pass"
            extraHeaders = "x-header: value"
            sni = "naive.example.com"
            certificates = "CERT"
            insecureConcurrency = 2
            sUoT = true
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { NaiveBean() }
        assertEquals("naive.example.com", back.serverAddress)
        assertEquals("naive-node", back.name)
        assertEquals("https", back.proto)
        assertEquals("user", back.username)
        assertEquals("pass", back.password)
        assertEquals("x-header: value", back.extraHeaders)
        assertEquals("naive.example.com", back.sni)
        assertEquals("CERT", back.certificates)
        assertEquals(2, back.insecureConcurrency.toInt())
        assertTrue(back.sUoT)
        assertEquals(bean, back)
    }

    @Test
    fun trojanGoRoundTrip() {
        val bean = TrojanGoBean().apply {
            serverAddress = "tg.example.com"
            serverPort = 443
            name = "trojan-go-node"
            password = "tg-password"
            sni = "tg.example.com"
            type = "ws"
            host = "cdn.example.com"
            path = "/tg"
            encryption = "none"
            plugin = "obfs"
            allowInsecure = true
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { TrojanGoBean() }
        assertEquals("tg.example.com", back.serverAddress)
        assertEquals("trojan-go-node", back.name)
        assertEquals("tg-password", back.password)
        assertEquals("tg.example.com", back.sni)
        assertEquals("ws", back.type)
        assertEquals("cdn.example.com", back.host)
        assertEquals("/tg", back.path)
        assertEquals("none", back.encryption)
        assertEquals("obfs", back.plugin)
        assertTrue(back.allowInsecure)
        assertEquals(bean, back)
    }

    @Test
    fun nekoRoundTrip() {
        val bean = NekoBean().apply {
            serverAddress = "neko.example.com"
            serverPort = 443
            name = "neko-node"
            plgId = "moe.matsuri.plugin.example"
            protocolId = "example"
            sharedStorage = JSONObject().put("key", "value")
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { NekoBean() }
        assertEquals("neko.example.com", back.serverAddress)
        assertEquals("neko-node", back.name)
        assertEquals("moe.matsuri.plugin.example", back.plgId)
        assertEquals("example", back.protocolId)
        assertEquals("value", back.sharedStorage.getString("key"))
    }

    @Test
    fun configBeanRoundTrip() {
        val bean = ConfigBean().apply {
            name = "custom-config"
            type = 1
            config = "{\"type\":\"wireguard\"}"
            initializeDefaultValues()
        }
        val back = roundTrip(bean) { ConfigBean() }
        assertEquals("custom-config", back.name)
        assertEquals(1, back.type.toInt())
        assertEquals("{\"type\":\"wireguard\"}", back.config)
        assertEquals(bean, back)
    }

    @Test
    fun proxyEntityVmessRoundTrip() {
        val vmess = VMessBean().apply {
            serverAddress = "entity-vmess.example.com"
            serverPort = 443
            name = "entity-vmess"
            uuid = "uuid-entity"
            encryption = "auto"
            alterId = 0
            type = "tcp"
            security = "none"
            initializeDefaultValues()
        }
        val entity = ProxyEntity(
            id = 9L,
            groupId = 4L,
            type = ProxyEntity.TYPE_VMESS,
            userOrder = 6L,
            tx = 0L,
            rx = 0L,
            status = 0,
            ping = -1,
            uuid = "entity-uuid",
            error = null,
            vmessBean = vmess,
        )
        val back = KryoConverters.deserialize(ProxyEntity(), KryoConverters.serialize(entity))
        assertEquals(9L, back.id)
        assertEquals(4L, back.groupId)
        assertEquals(ProxyEntity.TYPE_VMESS, back.type)
        assertEquals("entity-uuid", back.uuid)
        val backBean = back.vmessBean!!
        assertEquals("entity-vmess.example.com", backBean.serverAddress)
        assertEquals("uuid-entity", backBean.uuid)
        assertEquals("entity-vmess", backBean.name)
    }
}

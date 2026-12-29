package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.fmt.KryoConverters
import io.nekohasekai.sagernet.fmt.TypeMap
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.mieru.MieruBean
import io.nekohasekai.sagernet.fmt.naive.NaiveBean
import io.nekohasekai.sagernet.fmt.trojan_go.TrojanGoBean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plugin removal: Trojan-Go/Naive/Mieru and Hysteria1 non-UDP profiles are
 * skipped at import with a counted report, stored profiles stay readable
 * (bean + Kryo + TYPE codes unchanged), Hysteria1 UDP still imports.
 */
class PluginRemovalTest {

    private fun parse(text: String): ParseResult = runBlocking {
        RawUpdater.parseRawDetailed(text)
    }

    @Test
    fun pluginLinksSkippedAndCounted() {
        val result = parse(
            """
            trojan-go://pw@tg.example.com:443?sni=tg.example.com#TG
            naive+https://user:pass@naive.example.com:443#Naive
            ss://YWVzLTI1Ni1nY206c3MtcGFzc3dvcmQ@ss.example.com:8388#SS
            """.trimIndent()
        )
        assertEquals(1, result.proxies.size)
        assertEquals(2, result.skipped.size)
        assertTrue(result.skipped.all { it.reason == SkipReason.UNSUPPORTED_PLUGIN })
    }

    @Test
    fun hysteria1UdpImportsNonUdpSkipped() {
        val udp = parse("hysteria://hy1.example.com:443?auth=a&peer=hy1.example.com#HY1")
        assertEquals(1, udp.proxies.size)
        assertEquals(0, udp.skipped.size)

        val faketcp = parse(
            "hysteria://hy1.example.com:443?auth=a&protocol=faketcp#HY1-FakeTCP"
        )
        assertEquals(0, faketcp.proxies.size)
        assertEquals(1, faketcp.skipped.size)
        assertEquals(SkipReason.UNSUPPORTED_PLUGIN, faketcp.skipped[0].reason)
    }

    @Test
    fun clashPluginTypesSkippedAndCounted() {
        val result = parse(
            """
            proxies:
              - name: Mieru-1
                type: mieru
                server: mieru.example.com
                port: 443
              - name: HY1-FakeTCP
                type: hysteria
                server: hy1.example.com
                port: 443
                protocol: faketcp
              - name: HY1-UDP
                type: hysteria
                server: hy1.example.com
                port: 443
                protocol: udp
            """.trimIndent()
        )
        assertEquals(listOf("HY1-UDP"), result.proxies.map { it.name })
        assertEquals(2, result.skipped.size)
        assertTrue(result.skipped.all { it.reason == SkipReason.UNSUPPORTED_PLUGIN })
    }

    @Test
    fun storedPluginProfilesReadableButUnsupported() {
        // TYPE codes are a stored-data compatibility surface: never reused.
        assertEquals(7, ProxyEntity.TYPE_TROJAN_GO)
        assertEquals(9, ProxyEntity.TYPE_NAIVE)
        assertEquals(21, ProxyEntity.TYPE_MIERU)
        assertEquals(ProxyEntity.TYPE_TROJAN_GO, TypeMap["trojan-go"])
        assertEquals(ProxyEntity.TYPE_NAIVE, TypeMap["naive"])
        assertEquals(ProxyEntity.TYPE_MIERU, TypeMap["mieru"])

        val trojanGo = TrojanGoBean().apply {
            serverAddress = "tg.example.com"
            serverPort = 443
            password = "pw"
            initializeDefaultValues()
        }
        val restoredGo = KryoConverters.trojanGoDeserialize(
            KryoConverters.serialize(trojanGo)
        )
        assertEquals("tg.example.com", restoredGo.serverAddress)
        assertEquals("pw", restoredGo.password)
        assertTrue(
            ProxyEntity(type = ProxyEntity.TYPE_TROJAN_GO, trojanGoBean = restoredGo)
                .isUnsupportedPlugin()
        )

        val naive = NaiveBean().apply {
            serverAddress = "naive.example.com"
            serverPort = 443
            initializeDefaultValues()
        }
        val restoredNaive = KryoConverters.naiveDeserialize(
            KryoConverters.serialize(naive)
        )
        assertEquals("naive.example.com", restoredNaive.serverAddress)
        assertTrue(
            ProxyEntity(type = ProxyEntity.TYPE_NAIVE, naiveBean = restoredNaive)
                .isUnsupportedPlugin()
        )

        val mieru = MieruBean().apply {
            serverAddress = "mieru.example.com"
            serverPort = 443
            initializeDefaultValues()
        }
        val restoredMieru = KryoConverters.mieruDeserialize(
            KryoConverters.serialize(mieru)
        )
        assertEquals("mieru.example.com", restoredMieru.serverAddress)
        assertTrue(
            ProxyEntity(type = ProxyEntity.TYPE_MIERU, mieruBean = restoredMieru)
                .isUnsupportedPlugin()
        )

        val hyUdp = HysteriaBean().apply {
            protocolVersion = 1
            protocol = HysteriaBean.PROTOCOL_UDP
            initializeDefaultValues()
        }
        assertFalse(
            ProxyEntity(type = ProxyEntity.TYPE_HYSTERIA, hysteriaBean = hyUdp)
                .isUnsupportedPlugin()
        )
        val hyFakeTcp = HysteriaBean().apply {
            protocolVersion = 1
            protocol = HysteriaBean.PROTOCOL_FAKETCP
            initializeDefaultValues()
        }
        assertTrue(
            ProxyEntity(type = ProxyEntity.TYPE_HYSTERIA, hysteriaBean = hyFakeTcp)
                .isUnsupportedPlugin()
        )
    }
}

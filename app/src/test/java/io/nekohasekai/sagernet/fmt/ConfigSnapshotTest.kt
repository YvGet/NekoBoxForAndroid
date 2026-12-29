package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.IPv6Mode
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.hysteria.buildSingBoxOutboundHysteriaBean
import io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean
import io.nekohasekai.sagernet.fmt.shadowsocks.buildSingBoxOutboundShadowsocksBean
import io.nekohasekai.sagernet.fmt.trojan.TrojanBean
import io.nekohasekai.sagernet.fmt.tuic.TuicBean
import io.nekohasekai.sagernet.fmt.tuic.buildSingBoxOutboundTuicBean
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import io.nekohasekai.sagernet.fmt.v2ray.buildSingBoxOutboundStandardV2RayBean
import io.nekohasekai.sagernet.fmt.wireguard.WireGuardBean
import io.nekohasekai.sagernet.fmt.wireguard.buildSingBoxEndpointWireguardBean
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Exact outbound snapshots for mainstream protocols. These pin the
 * generated sing-box shape while ConfigBuilder inputs are being made
 * explicit; a deliberate field change must update the snapshot here.
 */
class ConfigSnapshotTest {

    @Test
    fun injectedSettingsDrivePureConfigDecisions() {
        val settings = ConfigBuildSettings(
            isVpn = true,
            allowAccess = false,
            remoteDns = "https://dns.google/dns-query\n# comment\n\n tls://1.1.1.1 ",
            directDns = "https://223.5.5.5/dns-query",
            enableDnsRouting = true,
            enableFakeDns = true,
            trafficSniffing = 1,
            ipv6Mode = IPv6Mode.PREFER,
            logLevel = 3,
            tunImplementation = 0,
            mtu = 9000,
            mixedPort = 2080,
            localProxyAuth = true,
            localProxyUser = "nekobox",
            localProxyPassword = "secret",
            bypassLanInCore = true,
            resolveDestination = true,
            globalCustomConfig = "",
            remoteDomainStrategy = "",
            directDomainStrategy = "ipv4_only",
            serverDomainStrategy = "prefer_ipv4",
        )

        assertEquals(
            listOf("https://dns.google/dns-query", "tls://1.1.1.1"),
            parseDnsList(settings.remoteDns),
        )
        assertEquals("debug", configLogLevel(settings.logLevel))
        assertEquals("info", configLogLevel(99))
        assertEquals(
            "prefer_ipv6",
            autoDnsDomainStrategy(settings.remoteDomainStrategy, settings.ipv6Mode),
        )
        assertEquals(
            "ipv4_only",
            autoDnsDomainStrategy(settings.directDomainStrategy, settings.ipv6Mode),
        )
        assertEquals(
            "prefer_ipv6",
            resolveInboundStrategy(settings.resolveDestination, settings.ipv6Mode),
        )
        assertEquals("", resolveInboundStrategy(false, settings.ipv6Mode))
    }

    @Test
    fun vlessSnapshot() {
        val bean = VMessBean().apply {
            serverAddress = "vless.example"
            serverPort = 443
            uuid = "11111111-1111-1111-1111-111111111111"
            alterId = -1
            encryption = "xtls-rprx-vision"
            security = "none"
            type = "tcp"
            initializeDefaultValues()
        }
        assertEquals(
            mapOf(
                "type" to "vless",
                "server" to "vless.example",
                "server_port" to 443L,
                "uuid" to "11111111-1111-1111-1111-111111111111",
                "flow" to "xtls-rprx-vision",
                "packet_encoding" to "",
            ),
            buildSingBoxOutboundStandardV2RayBean(bean).asMap(),
        )
    }

    @Test
    fun trojanSnapshot() {
        val bean = TrojanBean().apply {
            serverAddress = "trojan.example"
            serverPort = 443
            password = "secret"
            security = "tls"
            sni = "trojan.example"
            allowInsecure = true
            type = "tcp"
            initializeDefaultValues()
        }
        assertEquals(
            mapOf(
                "type" to "trojan",
                "server" to "trojan.example",
                "server_port" to 443L,
                "password" to "secret",
                "tls" to mapOf(
                    "enabled" to true,
                    "server_name" to "trojan.example",
                    "insecure" to true,
                ),
            ),
            buildSingBoxOutboundStandardV2RayBean(bean).asMap(),
        )
    }

    @Test
    fun hysteria2Snapshot() {
        val bean = HysteriaBean().apply {
            initializeDefaultValues()
            protocolVersion = 2
            serverAddress = "hy2.example"
            serverPorts = "443"
            authPayload = "secret"
            sni = "hy2.example"
            allowInsecure = true
            uploadMbps = 100
            downloadMbps = 100
        }
        assertEquals(
            mapOf(
                "type" to "hysteria2",
                "server" to "hy2.example",
                "server_port" to 443L,
                "hop_interval" to "10s",
                "up_mbps" to 100L,
                "down_mbps" to 100L,
                "password" to "secret",
                "tls" to mapOf(
                    "enabled" to true,
                    "server_name" to "hy2.example",
                    "alpn" to listOf("h3"),
                    "insecure" to true,
                ),
            ),
            buildSingBoxOutboundHysteriaBean(bean).asMap(),
        )
    }

    @Test
    fun tuicSnapshot() {
        val bean = TuicBean().apply {
            initializeDefaultValues()
            serverAddress = "tuic.example"
            serverPort = 443
            uuid = "22222222-2222-2222-2222-222222222222"
            token = "secret"
            congestionController = "bbr"
            sni = "tuic.example"
            allowInsecure = true
        }
        assertEquals(
            mapOf(
                "type" to "tuic",
                "server" to "tuic.example",
                "server_port" to 443L,
                "uuid" to "22222222-2222-2222-2222-222222222222",
                "password" to "secret",
                "congestion_control" to "bbr",
                "zero_rtt_handshake" to false,
                "tls" to mapOf(
                    "enabled" to true,
                    "server_name" to "tuic.example",
                    "insecure" to true,
                    "disable_sni" to false,
                ),
            ),
            buildSingBoxOutboundTuicBean(bean).asMap(),
        )
    }

    @Test
    fun shadowsocksSnapshot() {
        val bean = ShadowsocksBean().apply {
            initializeDefaultValues()
            serverAddress = "ss.example"
            serverPort = 8388
            method = "aes-256-gcm"
            password = "secret"
        }
        assertEquals(
            mapOf(
                "type" to "shadowsocks",
                "server" to "ss.example",
                "server_port" to 8388L,
                "method" to "aes-256-gcm",
                "password" to "secret",
            ),
            buildSingBoxOutboundShadowsocksBean(bean).asMap(),
        )
    }

    @Test
    fun wireGuardSnapshot() {
        val bean = WireGuardBean().apply {
            initializeDefaultValues()
            serverAddress = "vpn.example"
            serverPort = 51820
            localAddress = "172.16.0.2/32"
            privateKey = "private-key"
            peerPublicKey = "public-key"
            mtu = 1408
        }
        assertEquals(
            mapOf(
                "type" to "wireguard",
                "address" to listOf("172.16.0.2/32"),
                "private_key" to "private-key",
                "mtu" to 1408L,
                "peers" to listOf(
                    mapOf(
                        "address" to "vpn.example",
                        "port" to 51820L,
                        "public_key" to "public-key",
                        "allowed_ips" to listOf("0.0.0.0/0", "::/0"),
                    ),
                ),
            ),
            buildSingBoxEndpointWireguardBean(bean).asMap(),
        )
    }
}

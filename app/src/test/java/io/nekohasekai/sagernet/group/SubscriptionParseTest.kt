package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.http.HttpBean
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import io.nekohasekai.sagernet.fmt.trojan.TrojanBean
import io.nekohasekai.sagernet.fmt.trojan_go.TrojanGoBean
import io.nekohasekai.sagernet.fmt.tuic.TuicBean
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import io.nekohasekai.sagernet.fmt.v2ray.isTLS
import io.nekohasekai.sagernet.fmt.wireguard.WireGuardBean
import kotlinx.coroutines.runBlocking
import moe.matsuri.nb4a.proxy.anytls.AnyTLSBean
import moe.matsuri.nb4a.proxy.config.ConfigBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Regression tests for the subscription import parsers.
 *
 * The P0 tolerance fixes flipped the former KNOWN BUG baselines; P1
 * field completion flipped the last one (ech-opts.config). Everything
 * guards behavior that must not regress.
 */
class SubscriptionParseTest {

    private fun fixture(name: String): String =
        File("src/test/resources/subscription/$name").readText()

    private fun parse(name: String): List<AbstractBean>? = runBlocking {
        RawUpdater.parseRaw(fixture(name))
    }

    private fun parseOk(name: String): List<AbstractBean> {
        val result = parse(name)
        assertNotNull("parseRaw returned null for $name", result)
        return result!!
    }

    private inline fun <reified T : AbstractBean> List<AbstractBean>.byName(name: String): T {
        val bean = firstOrNull { it.name == name }
        assertNotNull("bean named $name not found in ${map { it.name }}", bean)
        assertTrue("$name is ${bean!!.javaClass.simpleName}, expected ${T::class.java.simpleName}", bean is T)
        return bean as T
    }

    // ---- Clash YAML: happy paths ----

    @Test
    fun clashBasicParsesAllTenBranches() {
        val beans = parseOk("clash-basic.yaml")
        assertEquals(10, beans.size)

        val ss = beans.byName<ShadowsocksBean>("SS-1")
        assertEquals("ss.example.com", ss.serverAddress)
        assertEquals(8388, ss.serverPort)
        assertEquals("aes-256-gcm", ss.method)
        assertEquals("ss-password", ss.password)

        val vmess = beans.byName<VMessBean>("VMess-1")
        assertEquals("11111111-1111-1111-1111-111111111111", vmess.uuid)
        assertEquals("tls", vmess.security)
        assertEquals("ws", vmess.type)
        assertEquals("vmess.example.com", vmess.host)
        assertEquals("/ws", vmess.path)

        val vless = beans.byName<VMessBean>("VLESS-1")
        assertTrue(vless.isVLESS)
        assertEquals("xtls-rprx-vision", vless.encryption)

        val trojan = beans.byName<TrojanBean>("Trojan-1")
        assertEquals("trojan-password", trojan.password)
        assertEquals("trojan.example.com", trojan.sni)

        val socks = beans.byName<SOCKSBean>("SOCKS-1")
        assertEquals("user1", socks.username)

        val http = beans.byName<HttpBean>("HTTP-1")
        assertEquals("http.example.com", http.sni)

        val hy2 = beans.byName<HysteriaBean>("HY2-1")
        assertEquals(2, hy2.protocolVersion)
        assertEquals("443", hy2.serverPorts)
        assertEquals("hy2-password", hy2.authPayload)
        assertEquals(50, hy2.uploadMbps)
        assertEquals(100, hy2.downloadMbps)

        val hy1 = beans.byName<HysteriaBean>("HY1-1")
        assertEquals(1, hy1.protocolVersion)
        assertEquals("hy1-auth", hy1.authPayload)

        val tuic = beans.byName<TuicBean>("TUIC-1")
        assertEquals("33333333-3333-3333-3333-333333333333", tuic.uuid)
        assertEquals("tuic-password", tuic.token)

        val anytls = beans.byName<AnyTLSBean>("AnyTLS-1")
        assertEquals("anytls-password", anytls.password)
        assertEquals("anytls.example.com", anytls.sni)
    }

    @Test
    fun clashVlessRealityParsesAndBackfillsFingerprint() {
        val beans = parseOk("clash-vless-reality.yaml")
        assertEquals(2, beans.size)

        val explicit = beans.byName<VMessBean>("VLESS-Reality")
        assertEquals("AbCdEfGhIjKlMnOpQrStUvWxYz0123456789abcdE", explicit.realityPubKey)
        assertEquals("ab12cd34", explicit.realityShortId)
        assertEquals("chrome", explicit.utlsFingerprint)
        assertEquals("tls", explicit.security)

        val backfilled = beans.byName<VMessBean>("VLESS-Reality-NoFP")
        assertEquals("firefox", backfilled.utlsFingerprint)
    }

    @Test
    fun clashVmessWsUpgradeAndGrpc() {
        val beans = parseOk("clash-vmess-ws.yaml")
        assertEquals(2, beans.size)

        val upgrade = beans.byName<VMessBean>("VMess-WS-Upgrade")
        assertEquals("httpupgrade", upgrade.type)
        assertEquals("ws.example.com", upgrade.host)
        assertEquals("/upgrade", upgrade.path)

        val grpc = beans.byName<VMessBean>("VMess-GRPC")
        assertEquals("grpc", grpc.type)
        assertEquals("GunService", grpc.path)
    }

    @Test
    fun clashSsPluginsTranslate() {
        val beans = parseOk("clash-ss-plugins.yaml")
        assertEquals(3, beans.size)

        val obfs = beans.byName<ShadowsocksBean>("SS-Obfs")
        assertTrue(obfs.plugin.contains("obfs-local"))
        assertTrue(obfs.plugin.contains("obfs=http"))
        assertTrue(obfs.plugin.contains("obfs-host=obfs.example.com"))

        val v2p = beans.byName<ShadowsocksBean>("SS-V2rayPlugin")
        assertTrue(v2p.plugin.contains("v2ray-plugin"))
        assertTrue(v2p.plugin.contains("host=v2p.example.com"))
        assertTrue(v2p.plugin.contains("mux=8"))
        // P0-7 fixed: opts["tls"] is honored; the plugin string carries tls.
        assertTrue(v2p.plugin.contains(";tls"))

        val unknown = beans.byName<ShadowsocksBean>("SS-UnknownPlugin")
        assertEquals("", unknown.plugin)
    }

    @Test
    fun clashUnsupportedTypesAreSkipped() {
        val beans = parseOk("clash-unsupported-types.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Kept", beans[0].name)
    }

    @Test
    fun clashDuplicateNamesKeptAtParseLayer() {
        val beans = parseOk("clash-dup-names.yaml")
        assertEquals(3, beans.size)
        assertTrue(beans.all { it.name == "Dup" })
    }

    // ---- Clash YAML: malformed entries & empty results ----

    @Test
    fun clashMissingTypeSkipsOnlyThatEntry() {
        // P0-2: the typeless entry is skipped, the valid one imports.
        val beans = parseOk("clash-malformed-missing-type.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Ok", beans[0].name)
    }

    @Test
    fun clashSsMissingServerSkipsOnlyThatEntry() {
        // P0-2: the serverless entry is skipped, the valid one imports.
        val beans = parseOk("clash-malformed-ss-missing-server.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Ok", beans[0].name)
    }

    @Test
    fun clashTextPortSkipsOnlyThatEntry() {
        // P0-2: a non-numeric port skips the entry, not the subscription.
        val beans = parseOk("clash-malformed-port-text.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Ok", beans[0].name)
    }

    @Test
    fun clashNumericHostnameIsTolerated() {
        // P0-2: a numeric hostname is coerced to its string form.
        val beans = parseOk("clash-numeric-hostname.yaml")
        assertEquals(2, beans.size)
        assertEquals("12345", beans.byName<HysteriaBean>("HY2-NumericHost").serverAddress)
    }

    @Test
    fun clashNoProxiesListReturnsNull() {
        // P0-2/P0-5: a proxies key without a list is a clean null, not a crash.
        assertNull(parse("clash-malformed-no-proxies-list.yaml"))
    }

    @Test
    fun clashSyntaxErrorFallsThroughToNull() {
        assertNull(parse("clash-syntax-error.yaml"))
    }

    @Test
    fun clashBoolVariantsAreTolerated() {
        // P0-2: boolean spellings normalize (true/"true"/"True"/1).
        val beans = parseOk("clash-bool-variants.yaml")
        assertEquals(4, beans.size)
        assertEquals("tls", beans.byName<VMessBean>("VMess-TlsStringTrue").security)
        assertEquals("tls", beans.byName<VMessBean>("VMess-TlsBoolTrue").security)
        assertEquals(true, beans.byName<HttpBean>("HTTP-TlsCapitalTrue").isTLS())
        assertEquals(true, beans.byName<AnyTLSBean>("AnyTLS-SkipVerifyOne").allowInsecure)
    }

    @Test
    fun clashEmptyProxiesReturnsNull() {
        // P0-1: an empty parse is null, so doUpdate errors and keeps old nodes.
        assertNull(parse("clash-empty-proxies.yaml"))
    }

    @Test
    fun clashAllUnknownTypesReturnsNull() {
        // P0-1: all-unknown types yield null, never an empty success.
        assertNull(parse("clash-all-unknown-types.yaml"))
    }

    @Test
    fun clashTuicTokenIsSkipped() {
        // P0-3: TUIC v4 (rejected by the builder) never imports.
        assertNull(parse("clash-tuic-token.yaml"))
    }

    @Test
    fun clashPhantomNodesAreSkipped() {
        // P0-3: every entry here is unusable (no server / no password /
        // no uuid / port out of range), so the parse is null.
        assertNull(parse("clash-phantom.yaml"))
    }

    @Test
    fun clashSpacedProxiesKeyIsSniffed() {
        // P0-5: the proxies-key sniff tolerates spacing variants.
        val beans = parseOk("clash-spaced-proxies-key.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Spaced", beans[0].name)
    }

    // ---- Share links & base64 ----

    @Test
    fun linksAllSchemesParse() {
        val beans = parseOk("links-all-schemes.txt")
        val names = beans.map { it.name }.toSet()
        val expected = setOf(
            "SS-Link", "VMess-Link", "VLESS-Link", "Trojan-Link", "TG-Link",
            "SOCKS-Link", "HTTP-Link", "HY1-Link", "HY2-Link", "TUIC-Link",
            "AnyTLS-Link", "Naive-Link",
        )
        assertEquals(expected, names)
    }

    @Test
    fun linksVmessVariantsParse() {
        val beans = parseOk("links-vmess-variants.txt")
        assertEquals(3, beans.size)
        val reality = beans.byName<VMessBean>("VLESS-Reality-Link")
        assertTrue(reality.isVLESS)
        assertEquals("xtls-rprx-vision", reality.encryption)
        assertEquals("AbCdEfGhIjKlMnOpQrStUvWxYz0123456789abcdE", reality.realityPubKey)
    }

    @Test
    fun linksSsVariantsParse() {
        val beans = parseOk("links-ss-variants.txt")
        assertEquals(3, beans.size)
        assertEquals("aes-256-gcm", beans.byName<ShadowsocksBean>("SS-Link").method)
        assertEquals("aes-128-gcm", beans.byName<ShadowsocksBean>("SS-Legacy").method)
        assertEquals("pw-plain", beans.byName<ShadowsocksBean>("SS-Plain").password)
    }

    @Test
    fun linksMixedBadSkipsBadLines() {
        val beans = parseOk("links-mixed-bad.txt")
        // P0-3: the nameless phantom bean is filtered out at import.
        assertEquals(setOf("SS-Link", "Trojan-Ok"), beans.map { it.name }.toSet())
    }

    @Test
    fun linksIpv6Parse() {
        val beans = parseOk("links-ipv6.txt")
        assertEquals(2, beans.size)
        assertEquals("2001:db8::1", beans.byName<ShadowsocksBean>("SS-IPv6").serverAddress)
        assertEquals("2001:db8::2", beans.byName<VMessBean>("VLESS-IPv6").serverAddress)
    }

    @Test
    fun base64SubscriptionParses() {
        val beans = parseOk("sub-base64.txt")
        assertEquals(setOf("SS-Link", "Trojan-Sub"), beans.map { it.name }.toSet())
    }

    @Test
    fun base64UrlSafeNoPaddingMultilineParses() {
        val beans = parseOk("sub-base64-urlsafe-nopad.txt")
        assertEquals(setOf("SS-Link", "Trojan-Sub"), beans.map { it.name }.toSet())
    }

    @Test
    fun base64WrappedYamlIsRetried() {
        // P0-5: base64-wrapped YAML gets a full re-parse.
        val beans = parseOk("sub-base64-yaml.txt")
        assertEquals(1, beans.size)
        assertEquals("SS-B64Yaml", beans[0].name)
    }

    // ---- JSON ----

    @Test
    fun singBoxOutboundsBecomeConfigBeans() {
        val beans = parseOk("singbox-outbounds.json")
        assertEquals(2, beans.size)
        val names = beans.map { it.name }.toSet()
        assertEquals(setOf("ss-out", "vless-out"), names)
        assertTrue(beans.all { it is ConfigBean })
        // Baseline: endpoints[] is dropped entirely (P2-2 territory).
    }

    @Test
    fun singBoxSingleOutboundParses() {
        val beans = parseOk("singbox-single-outbound.json")
        assertEquals(1, beans.size)
        assertTrue(beans[0] is ConfigBean)
    }

    @Test
    fun unknownJsonReturnsNull() {
        // P0-1/P0-5: unrecognised JSON is null, never an empty success.
        assertNull(parse("json-unknown.json"))
    }

    @Test
    fun trojanGoJsonParsesFully() {
        val beans = parseOk("trojango.json")
        assertEquals(1, beans.size)
        val bean = beans[0] as TrojanGoBean
        assertEquals("tg.example.com", bean.serverAddress)
        assertEquals(443, bean.serverPort)
        // P0-7 fixed: array password and ssl/websocket/shadowsocks
        // objects are read properly.
        assertEquals("tg-password", bean.password)
        assertEquals("tg.example.com", bean.sni)
        assertEquals("ws", bean.type)
        assertEquals("tg.example.com", bean.host)
        assertEquals("/tg", bean.path)
        assertEquals("ss;aes-256-gcm:ss-pw", bean.encryption)
    }

    @Test
    fun trojanGoJsonMissingPasswordIsSkipped() {
        // P0-3/P0-7: a passwordless Trojan-Go entry is unusable and skipped.
        assertNull(parse("trojango-no-password.json"))
    }

    @Test
    fun ssJsonParses() {
        val beans = parseOk("ss.json")
        assertEquals(1, beans.size)
        val ss = beans[0] as ShadowsocksBean
        assertEquals("aes-256-gcm", ss.method)
        assertEquals("ss-password", ss.password)
    }

    @Test
    fun hysteria1JsonParses() {
        val beans = parseOk("hysteria1.json")
        assertEquals(1, beans.size)
        val hy = beans[0] as HysteriaBean
        assertEquals(1, hy.protocolVersion)
    }

    @Test
    fun jsonArraySkipsUnknownElements() {
        val beans = parseOk("json-array.json")
        assertEquals(2, beans.size)
        assertTrue(beans.any { it is ShadowsocksBean })
        assertTrue(beans.any { it is TrojanGoBean })
    }

    // ---- WireGuard & misc ----

    @Test
    fun wireGuardConfSplitsPeers() {
        // P0-3: multi-section parsing keeps every [Peer].
        val beans = parseOk("wireguard.conf")
        assertEquals(2, beans.size)
        val first = beans[0] as WireGuardBean
        assertEquals("wg1.example.com", first.serverAddress)
        assertEquals(51820, first.serverPort)
        assertEquals(1280, first.mtu)
        assertEquals("1, 2, 3", first.reserved)
        val second = beans[1] as WireGuardBean
        assertEquals("wg2.example.com", second.serverAddress)
        assertNotNull(second.peerPreSharedKey)
    }

    @Test
    fun wireGuardBadConfReturnsNull() {
        // P0-1: a peer without a public key yields null, not empty success.
        assertNull(parse("wireguard-bad.conf"))
    }

    @Test
    fun emptyAndHtmlReturnNull() {
        assertNull(parse("empty.txt"))
        assertNull(parse("html-error.html"))
    }

    // ---- External-evidence cases (upstream issue corpus) ----

    @Test
    fun clashAliasesOver50Parse() {
        // P0-2 (upstream #1042): the alias cap is raised; anchored
        // airport configs parse fully.
        val beans = parseOk("clash-aliases-over-50.yaml")
        assertEquals(60, beans.size)
    }

    @Test
    fun largeSubscriptionWithBadNodesBaseline() {
        // Upstream #1130: ~650-node subscriptions fail wholesale today.
        val text = buildString {
            appendLine("proxies:")
            for (i in 0 until 650) {
                appendLine("  - name: Node-$i")
                appendLine("    type: ss")
                appendLine("    server: n$i.example.com")
                appendLine("    port: 8388")
                appendLine("    cipher: aes-256-gcm")
                appendLine("    password: pw$i")
            }
            // A few malformed entries mixed in.
            appendLine("  - name: Bad-1")
            appendLine("    type: ss")
            appendLine("    port: 8388")
            appendLine("    cipher: aes-256-gcm")
            appendLine("    password: pw")
            appendLine("  - name: Bad-2")
            appendLine("    type: ss")
            appendLine("    server: bad2.example.com")
            appendLine("    port: https")
            appendLine("    cipher: aes-256-gcm")
            appendLine("    password: pw")
        }
        // P0-2: the 650 valid nodes import; the 2 malformed ones skip.
        val beans = runBlocking { RawUpdater.parseRaw(text) }
        assertNotNull(beans)
        assertEquals(650, beans!!.size)
    }

    @Test
    fun clashEchOptsBaseline() {
        val beans = parseOk("clash-ech-opts.yaml")
        assertEquals(1, beans.size)
        val vmess = beans.byName<VMessBean>("VMess-ECH")
        assertEquals(true, vmess.enableECH)
        // P1 field completion (upstream #1174): ech-opts.config is mapped.
        assertEquals(
            "AEFEAEQwAAAAAAAABwAAc3RlYWx0aC5leGFtcGxlLmNvbQAA", vmess.echConfig
        )
    }

    @Test
    fun clashFieldCompletion() {
        val beans = parseOk("clash-fields.yaml")
        // Hy2-BadObfs is skipped: sing-box only implements salamander.
        assertEquals(5, beans.size)

        val vmess = beans.byName<VMessBean>("VMess-Smux")
        assertEquals(2, vmess.muxType) // yamux
        assertEquals(8, vmess.muxConcurrency)
        assertTrue(vmess.certificates.contains("BEGIN CERTIFICATE"))

        val ss = beans.byName<ShadowsocksBean>("SS-UoT")
        assertEquals(true, ss.sUoT)

        val hy2 = beans.byName<HysteriaBean>("Hy2-Fields")
        assertEquals(30, hy2.hopInterval)
        assertTrue(hy2.caText.contains("BEGIN CERTIFICATE"))

        val tuic = beans.byName<TuicBean>("Tuic-Fields")
        assertEquals(1400, tuic.mtu)
        assertTrue(tuic.caText.contains("BEGIN CERTIFICATE"))

        val anytls = beans.byName<AnyTLSBean>("AnyTLS-ECH")
        assertEquals(
            "AEFEAEQwAAAAAAAABwAAc3RlYWx0aC5leGFtcGxlLmNvbQAA", anytls.echConfig
        )
    }

    @Test
    fun sip008ParsesServers() {
        val result = runBlocking {
            RawUpdater.parseRawDetailed(fixture("sip008.json"))
        }
        assertEquals(2, result.proxies.size)
        val ss1 = result.proxies.byName<ShadowsocksBean>("SIP008-SS1")
        assertEquals("ss1.example.com", ss1.serverAddress)
        assertEquals(8388, ss1.serverPort)
        assertEquals("aes-256-gcm", ss1.method)
        assertTrue(ss1.plugin.contains("obfs-local"))
        // The password-less third server is skipped with a reason.
        assertEquals(1, result.skipped.size)
        assertEquals(SkipReason.MISSING_CREDENTIAL, result.skipped[0].reason)
    }

    @Test
    fun tuicLinkVariantsParse() {
        val beans = parseOk("links-tuic-variants.txt")
        assertEquals(4, beans.size)

        val standard = beans.byName<TuicBean>("Tuic-Standard")
        assertEquals("11111111-1111-1111-1111-111111111111", standard.uuid)
        assertEquals("tuic-password", standard.token)
        assertEquals(true, standard.allowInsecure)
        assertEquals(true, standard.reduceRTT)

        // 3x-ui shape: base64(uuid:password) userinfo (upstream #1090).
        val b64 = beans.byName<TuicBean>("Tuic-3xui-B64")
        assertEquals("33333333-3333-3333-3333-333333333333", b64.uuid)
        assertEquals("tuic-pass-3xui", b64.token)

        val dash = beans.byName<TuicBean>("Tuic-DashParams")
        assertEquals("bbr", dash.congestionController)
        assertEquals("quic", dash.udpRelayMode)
        assertEquals(true, dash.disableSNI)

        val hy2 = beans.byName<HysteriaBean>("Hy2-Bandwidth")
        assertEquals(50, hy2.uploadMbps)
        assertEquals(200, hy2.downloadMbps)
    }

    @Test
    fun clashXhttpNodeIsSkipped() {
        // P0-3: xhttp is unmappable on sing-box; the node is skipped
        // explicitly instead of importing as a dead TCP node.
        val beans = parseOk("clash-xhttp.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Ok", beans[0].name)
    }

    @Test
    fun clashVlessEncryptionNodeIsSkipped() {
        // P0-3: mlkem768x25519plus encryption is unmappable on sing-box;
        // the node is skipped instead of importing without its encryption.
        val beans = parseOk("clash-vless-encryption.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Ok", beans[0].name)
    }

    @Test
    fun clashFullAirportOnlyTakesProxies() {
        val beans = parseOk("clash-full-airport.yaml")
        assertEquals(1, beans.size)
        assertEquals("SS-Airport", beans[0].name)
    }

    @Test
    fun hy2AliasSchemesBothParse() {
        val beans = parseOk("links-hy2-alias.txt")
        assertEquals(setOf("HY2-Long", "HY2-Short"), beans.map { it.name }.toSet())
        assertTrue(beans.all { it is HysteriaBean && it.protocolVersion == 2 })
    }

    @Test
    fun singBoxLegacyDnsOutboundsStillImport() {
        // Legacy DNS sections are dropped with the rest of the non-outbound
        // config; the outbounds themselves import as ConfigBeans. Core-level
        // rejection of legacy DNS (sing-box 1.14) is a P1 translation task.
        val beans = parseOk("singbox-legacy-dns.json")
        assertEquals(1, beans.size)
        assertEquals("ss-out", beans[0].name)
    }

    @Test
    fun htmlLoginPageReturnsNull() {
        assertNull(parse("html-login.html"))
    }

    // ---- Output layer: parsed beans build sane outbounds ----

    @Test
    fun parsedBeansBuildOutbounds() {
        val beans = parseOk("clash-basic.yaml")

        val ssMap = io.nekohasekai.sagernet.fmt.shadowsocks.buildSingBoxOutboundShadowsocksBean(
            beans.byName("SS-1")
        ).asMap()
        assertEquals("shadowsocks", ssMap["type"])
        assertEquals("ss.example.com", ssMap["server"])

        val vless = beans.byName<VMessBean>("VLESS-1")
        // Short-circuit the builder's DataStore reads (unavailable on JVM).
        vless.allowInsecure = true
        vless.utlsFingerprint = "chrome"
        val vlessMap = io.nekohasekai.sagernet.fmt.v2ray.buildSingBoxOutboundStandardV2RayBean(
            vless
        ).asMap()
        assertEquals("vless", vlessMap["type"])
        assertEquals("xtls-rprx-vision", vlessMap["flow"])

        val hy2 = beans.byName<HysteriaBean>("HY2-1")
        hy2.allowInsecure = true // short-circuit DataStore in JVM tests
        val hy2Map = io.nekohasekai.sagernet.fmt.hysteria.buildSingBoxOutboundHysteriaBean(hy2).asMap()
        assertEquals("hysteria2", hy2Map["type"])
    }
}

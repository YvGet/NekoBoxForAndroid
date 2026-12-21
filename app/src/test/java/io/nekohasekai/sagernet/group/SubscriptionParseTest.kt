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
 * Baseline tests for the subscription import parsers.
 *
 * Assertions marked KNOWN BUG pin today's defective behavior so the P0
 * tolerance fixes flip them deliberately; every other assertion is a
 * regression guard that must keep passing after the fixes.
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
        // KNOWN BUG (P0-7): tls:true is ignored because the parser checks
        // opts["mode"] instead of opts["tls"]; the plugin string has no tls.
        assertTrue("KNOWN BUG: v2ray-plugin tls missing", !v2p.plugin.contains(";tls"))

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

    // ---- Clash YAML: known-bug baselines ----

    @Test
    fun clashMissingTypeCurrentlyFailsWholeParse() {
        // KNOWN BUG (P0-2): `proxy["type"] as String` on a missing type throws
        // out of parseRaw instead of skipping the entry.
        try {
            parse("clash-malformed-missing-type.yaml")
            fail("expected parse to throw")
        } catch (expected: Exception) {
            // baseline: whole subscription import fails
        }
    }

    @Test
    fun clashSsMissingServerCurrentlyFailsWholeParse() {
        // KNOWN BUG (P0-2): `proxy["server"] as String` throws on null.
        try {
            parse("clash-malformed-ss-missing-server.yaml")
            fail("expected parse to throw")
        } catch (expected: Exception) {
        }
    }

    @Test
    fun clashTextPortCurrentlyFailsWholeParse() {
        // KNOWN BUG (P0-2): NumberFormatException escapes the YAMLException catch.
        try {
            parse("clash-malformed-port-text.yaml")
            fail("expected parse to throw")
        } catch (expected: NumberFormatException) {
        }
    }

    @Test
    fun clashNumericHostnameCurrentlyFailsWholeParse() {
        // KNOWN BUG (P0-2): YAML parses 12345 as Long; `as String` throws.
        try {
            parse("clash-numeric-hostname.yaml")
            fail("expected parse to throw")
        } catch (expected: ClassCastException) {
        }
    }

    @Test
    fun clashNoProxiesListCurrentlyThrows() {
        // KNOWN BUG (P0-2/P0-5): error() escapes parseRaw as IllegalStateException.
        try {
            parse("clash-malformed-no-proxies-list.yaml")
            fail("expected parse to throw")
        } catch (expected: IllegalStateException) {
        }
    }

    @Test
    fun clashSyntaxErrorFallsThroughToNull() {
        assertNull(parse("clash-syntax-error.yaml"))
    }

    @Test
    fun clashBoolVariantsBaseline() {
        val beans = parseOk("clash-bool-variants.yaml")
        assertEquals(4, beans.size)

        // KNOWN BUG (P0-2): string "true" is not accepted for vmess tls.
        val stringTrue = beans.byName<VMessBean>("VMess-TlsStringTrue")
        assertEquals("none", stringTrue.security)

        val boolTrue = beans.byName<VMessBean>("VMess-TlsBoolTrue")
        assertEquals("tls", boolTrue.security)

        // KNOWN BUG (P0-2): "True" capitalised is not accepted for http tls.
        val http = beans.byName<HttpBean>("HTTP-TlsCapitalTrue")
        assertEquals(false, http.isTLS())

        // KNOWN BUG (P0-2): numeric 1 is not accepted for skip-cert-verify.
        val anytls = beans.byName<AnyTLSBean>("AnyTLS-SkipVerifyOne")
        assertEquals(false, anytls.allowInsecure)
    }

    @Test
    fun clashEmptyProxiesCurrentlyReturnsEmptyList() {
        // KNOWN BUG (P0-1): empty list (not null) makes doUpdate wipe the group.
        val beans = parse("clash-empty-proxies.yaml")
        assertNotNull(beans)
        assertEquals(0, beans!!.size)
    }

    @Test
    fun clashAllUnknownTypesCurrentlyReturnsEmptyList() {
        // KNOWN BUG (P0-1): same empty-list wipe path.
        val beans = parse("clash-all-unknown-types.yaml")
        assertNotNull(beans)
        assertEquals(0, beans!!.size)
    }

    @Test
    fun clashTuicTokenCurrentlyImportsAsV4() {
        // KNOWN BUG (P0-3): TUIC v4 imports fine but the builder rejects it.
        val beans = parseOk("clash-tuic-token.yaml")
        assertEquals(1, beans.size)
        assertEquals(4, beans.byName<TuicBean>("TUIC-V4").protocolVersion)
    }

    @Test
    fun clashPhantomNodesCurrentlyImport() {
        // KNOWN BUG (P0-3): missing server/password/uuid and out-of-range
        // ports import with default values instead of being skipped.
        val beans = parseOk("clash-phantom.yaml")
        assertEquals(4, beans.size)
        assertEquals("127.0.0.1", beans.byName<AnyTLSBean>("AnyTLS-NoServer").serverAddress)
        assertEquals(70000, beans.byName<ShadowsocksBean>("SS-BadPortRange").serverPort)
    }

    @Test
    fun clashSpacedProxiesKeyCurrentlyMissed() {
        // KNOWN BUG (P0-5): sniffing looks for the literal "proxies:".
        assertNull(parse("clash-spaced-proxies-key.yaml"))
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
        // KNOWN BUG (P0-3): one bad line imports as a nameless phantom bean.
        assertEquals(setOf("SS-Link", "", "Trojan-Ok"), beans.map { it.name }.toSet())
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
    fun base64WrappedYamlCurrentlyMissed() {
        // KNOWN BUG (P0-5): decoded YAML is only fed to the link parser.
        assertNull(parse("sub-base64-yaml.txt"))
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
    fun unknownJsonCurrentlyReturnsEmptyList() {
        // KNOWN BUG (P0-1): unrecognised JSON shape returns empty list.
        val beans = parse("json-unknown.json")
        assertNotNull(beans)
        assertEquals(0, beans!!.size)
    }

    @Test
    fun trojanGoJsonBaseline() {
        val beans = parseOk("trojango.json")
        assertEquals(1, beans.size)
        val bean = beans[0] as TrojanGoBean
        assertEquals("tg.example.com", bean.serverAddress)
        assertEquals(443, bean.serverPort)
        // KNOWN BUG (P0-7): the array password is lost (JSONArray is not a
        // List), so the bean imports with an empty password.
        assertEquals("", bean.password)
        // KNOWN BUG (P0-7): ssl/websocket/shadowsocks are read with
        // optJSONArray, so sni/type/encryption never land.
        assertEquals("", bean.sni)
        assertTrue(bean.type.isNullOrBlank() || bean.type == "original")
    }

    @Test
    fun trojanGoJsonMissingPasswordCurrentlyLost() {
        // KNOWN BUG (P0-7): get("password") throws, whole JSON falls through.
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
    fun wireGuardConfCurrentlyMergesPeers() {
        // KNOWN BUG (P0-3): ini4j without multi-section mode merges the
        // two [Peer] sections, so only one peer survives (the last one's
        // fields win).
        val beans = parseOk("wireguard.conf")
        assertEquals(1, beans.size)
        val bean = beans[0] as WireGuardBean
        assertEquals("wg2.example.com", bean.serverAddress)
        assertEquals(51821, bean.serverPort)
        assertEquals(1280, bean.mtu)
        assertNotNull(bean.peerPreSharedKey)
    }

    @Test
    fun wireGuardBadConfCurrentlyReturnsEmptyList() {
        // KNOWN BUG (P0-1): the failed WireGuard parse falls through to the
        // link parser, whose empty list is returned as success.
        val beans = parse("wireguard-bad.conf")
        assertNotNull(beans)
        assertEquals(0, beans!!.size)
    }

    @Test
    fun emptyAndHtmlReturnNull() {
        assertNull(parse("empty.txt"))
        assertNull(parse("html-error.html"))
    }

    // ---- External-evidence cases (upstream issue corpus) ----

    @Test
    fun clashAliasesOver50CurrentlyRejected() {
        // KNOWN BUG (P0-2, upstream #1042): SnakeYAML's default alias cap
        // (50) rejects the whole subscription; the YAMLException is caught
        // and parsing falls through to null.
        assertNull(parse("clash-aliases-over-50.yaml"))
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
        // KNOWN BUG (P0-2): one bad node throws and the whole update fails.
        try {
            runBlocking { RawUpdater.parseRaw(text) }
            fail("expected parse to throw")
        } catch (expected: Exception) {
        }
    }

    @Test
    fun clashEchOptsBaseline() {
        val beans = parseOk("clash-ech-opts.yaml")
        assertEquals(1, beans.size)
        val vmess = beans.byName<VMessBean>("VMess-ECH")
        assertEquals(true, vmess.enableECH)
        // KNOWN BUG (P1 field completion, upstream #1174): ech-opts.config
        // is silently dropped; the node itself must not be lost.
        assertTrue(vmess.echConfig.isNullOrBlank())
    }

    @Test
    fun clashXhttpCurrentlyFallsBackToTcp() {
        // KNOWN BUG (P0-3): xhttp is unmappable on sing-box; today the node
        // silently imports as plain TCP and will never connect.
        val beans = parseOk("clash-xhttp.yaml")
        assertEquals(2, beans.size)
        assertEquals("tcp", beans.byName<VMessBean>("VLESS-XHTTP").type)
    }

    @Test
    fun clashVlessEncryptionCurrentlyIgnored() {
        // KNOWN BUG (P0-3): mlkem768x25519plus encryption is unmappable on
        // sing-box; today the node imports without it and will fail.
        val beans = parseOk("clash-vless-encryption.yaml")
        assertEquals(2, beans.size)
        assertNotNull(beans.firstOrNull { it.name == "VLESS-PQ" })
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

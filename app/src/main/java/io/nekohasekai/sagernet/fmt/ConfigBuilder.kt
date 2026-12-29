package io.nekohasekai.sagernet.fmt

import android.widget.Toast
import io.nekohasekai.sagernet.*
import io.nekohasekai.sagernet.bg.VpnService
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.ProxyGroup
import io.nekohasekai.sagernet.database.RuleEntity
import io.nekohasekai.sagernet.database.UnsupportedProfileException
import io.nekohasekai.sagernet.database.ProxyEntity.Companion.TYPE_CONFIG
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.hysteria.buildSingBoxOutboundHysteriaBean
import io.nekohasekai.sagernet.fmt.internal.ChainBean
import io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean
import io.nekohasekai.sagernet.fmt.shadowsocks.buildSingBoxOutboundShadowsocksBean
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import io.nekohasekai.sagernet.fmt.socks.buildSingBoxOutboundSocksBean
import io.nekohasekai.sagernet.fmt.ssh.SSHBean
import io.nekohasekai.sagernet.fmt.ssh.buildSingBoxOutboundSSHBean
import io.nekohasekai.sagernet.fmt.tuic.TuicBean
import io.nekohasekai.sagernet.fmt.tuic.buildSingBoxOutboundTuicBean
import io.nekohasekai.sagernet.fmt.v2ray.StandardV2RayBean
import io.nekohasekai.sagernet.fmt.v2ray.buildSingBoxOutboundStandardV2RayBean
import io.nekohasekai.sagernet.fmt.wireguard.WireGuardBean
import io.nekohasekai.sagernet.fmt.wireguard.buildSingBoxEndpointWireguardBean
import io.nekohasekai.sagernet.ktx.isIpAddress
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.utils.PackageCache
import moe.matsuri.nb4a.*
import moe.matsuri.nb4a.SingBoxOptions.*
import moe.matsuri.nb4a.proxy.anytls.AnyTLSBean
import moe.matsuri.nb4a.proxy.anytls.buildSingBoxOutboundAnyTLSBean
import moe.matsuri.nb4a.proxy.config.ConfigBean
import moe.matsuri.nb4a.proxy.shadowtls.ShadowTLSBean
import moe.matsuri.nb4a.proxy.shadowtls.buildSingBoxOutboundShadowTLSBean
import moe.matsuri.nb4a.utils.JavaUtil.gson
import moe.matsuri.nb4a.utils.Util
import moe.matsuri.nb4a.utils.listByLineOrComma
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

const val TAG_MIXED = "mixed-in"

const val TAG_PROXY = "proxy"
const val TAG_DIRECT = "direct"
const val TAG_BYPASS = "bypass"
const val TAG_BLOCK = "block"

const val LOCALHOST = "127.0.0.1"

class ConfigBuildResult(
    var config: String,
    var mainEntId: Long,
    var trafficMap: Map<String, List<ProxyEntity>>,
    var profileTagMap: Map<Long, String>,
    val selectorGroupId: Long,
)

private fun currentConfigBuildSettings(forTest: Boolean): ConfigBuildSettings {
    val localProxyAuth = DataStore.localProxyAuth
    return ConfigBuildSettings(
        isVpn = DataStore.serviceMode == Key.MODE_VPN,
        allowAccess = DataStore.allowAccess,
        remoteDns = DataStore.remoteDns,
        directDns = DataStore.directDns,
        enableDnsRouting = DataStore.enableDnsRouting,
        enableFakeDns = DataStore.enableFakeDns,
        trafficSniffing = DataStore.trafficSniffing,
        ipv6Mode = DataStore.ipv6Mode,
        logLevel = DataStore.logLevel,
        tunImplementation = DataStore.tunImplementation,
        mtu = DataStore.mtu,
        mixedPort = DataStore.mixedPort,
        localProxyAuth = localProxyAuth,
        localProxyUser = DataStore.localProxyUser,
        // Preserve the old side-effect boundary: test configs never
        // materialize the local proxy password.
        localProxyPassword = if (!forTest && localProxyAuth) {
            DataStore.ensureLocalProxyPassword()
        } else {
            ""
        },
        bypassLanInCore = DataStore.bypassLanInCore,
        resolveDestination = DataStore.resolveDestination,
        globalCustomConfig = DataStore.globalCustomConfig,
        remoteDomainStrategy = SingBoxOptionsUtil.domainStrategy("dns-remote"),
        directDomainStrategy = SingBoxOptionsUtil.domainStrategy("dns-direct"),
        serverDomainStrategy = SingBoxOptionsUtil.domainStrategy("server"),
    )
}

// Explicit snapshot of every database input buildConfig() reads: the main
// profile's group, every group/profile reachable through selector groups,
// route-rule outbounds, chains and front/landing proxies, the enabled
// rules, and the selector group members. The production entry point
// captures SagerDatabase once (currentConfigBuildData); tests inject an
// in-memory value instead of depending on Android/Room. The snapshot must
// be captured for the same forTest/forExport mode it is used with.
class ConfigBuildData(
    val group: ProxyGroup?,
    val groupsById: Map<Long, ProxyGroup>,
    val profilesById: Map<Long, ProxyEntity>,
    val rules: List<RuleEntity>,
    val extraProxies: Map<Long, ProxyEntity>,
    val selectorProfiles: List<ProxyEntity>,
    val buildSelector: Boolean,
)

private fun currentConfigBuildData(
    proxy: ProxyEntity,
    forTest: Boolean,
    forExport: Boolean,
): ConfigBuildData {
    val group = SagerDatabase.groupDao.getById(proxy.groupId)

    // First config build on a fresh install must materialize the default
    // split-routing rules; they used to appear only after opening the
    // route page, leaving everyone else in silent global-proxy mode.
    if (!forTest) ProfileManager.ensureDefaultRules()
    val extraRules = if (forTest) listOf() else SagerDatabase.rulesDao.enabledRules()
    val extraProxies =
        if (forTest) mapOf() else SagerDatabase.proxyDao.getEntities(extraRules.mapNotNull { rule ->
            rule.outbound.takeIf { it > 0 && it != proxy.id }
        }.toHashSet().toList()).associateBy { it.id }
    val buildSelector = !forTest && group?.isSelector == true && !forExport
    val selectorProfiles =
        if (buildSelector) SagerDatabase.proxyDao.getByGroup(group.id) else listOf()

    val groupsById = LinkedHashMap<Long, ProxyGroup>()
    val profilesById = LinkedHashMap<Long, ProxyEntity>()
    fun rememberGroup(value: ProxyGroup?) {
        if (value != null) groupsById.putIfAbsent(value.id, value)
    }
    fun rememberProfile(value: ProxyEntity?) {
        if (value != null) profilesById.putIfAbsent(value.id, value)
    }
    rememberGroup(group)
    rememberProfile(proxy)
    selectorProfiles.forEach(::rememberProfile)
    extraProxies.values.forEach(::rememberProfile)

    // Capture the chain closure of a seed profile. The visited set keeps a
    // stored cycle from hanging the capture; buildConfig's own chain
    // resolution keeps its previous behaviour for such data.
    val visitedChains = HashSet<Long>()
    fun captureChain(entity: ProxyEntity) {
        val bean = entity.requireBean()
        if (bean !is ChainBean || !visitedChains.add(entity.id)) return
        val beans = SagerDatabase.proxyDao.getEntities(bean.proxies)
        val beansMap = beans.associateBy { it.id }
        for (proxyId in bean.proxies) {
            val item = beansMap[proxyId] ?: continue
            rememberProfile(item)
            captureChain(item)
        }
    }

    // Every seed buildConfig resolves a chain for: the main profile, the
    // selector members and the route-rule outbounds. Each seed's group and
    // front/landing proxies are read exactly as resolveChain read them.
    val seeds = ArrayList<ProxyEntity>().apply {
        add(proxy)
        addAll(selectorProfiles)
        addAll(extraProxies.values)
    }
    val lookedUpGroups = HashSet<Long>()
    for (seed in seeds) {
        if (lookedUpGroups.add(seed.groupId)) {
            val seedGroup =
                if (seed.groupId == proxy.groupId) group
                else SagerDatabase.groupDao.getById(seed.groupId)
            rememberGroup(seedGroup)
            seedGroup?.frontProxy?.let {
                rememberProfile(SagerDatabase.proxyDao.getById(it))
            }
            seedGroup?.landingProxy?.let {
                rememberProfile(SagerDatabase.proxyDao.getById(it))
            }
        }
        captureChain(seed)
    }

    return ConfigBuildData(
        group = group,
        groupsById = groupsById,
        profilesById = profilesById,
        rules = extraRules,
        extraProxies = extraProxies,
        selectorProfiles = selectorProfiles,
        buildSelector = buildSelector,
    )
}

fun buildConfig(
    proxy: ProxyEntity,
    forTest: Boolean = false,
    forExport: Boolean = false,
    injectedSettings: ConfigBuildSettings? = null,
    injectedData: ConfigBuildData? = null,
): ConfigBuildResult {

    if (proxy.type == TYPE_CONFIG) {
        val bean = proxy.requireBean() as ConfigBean
        if (bean.type == 0) {
            return ConfigBuildResult(
                bean.config,
                proxy.id, //
                mapOf(TAG_PROXY to listOf(proxy)), //
                mapOf(proxy.id to TAG_PROXY), //
                -1L
            )
        }
    }

    val settings = injectedSettings ?: currentConfigBuildSettings(forTest)
    val data = injectedData ?: currentConfigBuildData(proxy, forTest, forExport)
    val trafficMap = HashMap<String, List<ProxyEntity>>()
    val tagMap = HashMap<Long, String>()
    val globalOutbounds = HashMap<Long, String>()
    val selectorNames = SelectorNameAllocator()
    val group = data.group

    fun ProxyEntity.resolveChainInternal(): MutableList<ProxyEntity> {
        val bean = requireBean()
        if (bean is ChainBean) {
            val beanList = ArrayList<ProxyEntity>()
            for (proxyId in bean.proxies) {
                val item = data.profilesById[proxyId] ?: continue
                beanList.addAll(item.resolveChainInternal())
            }
            return beanList.asReversed()
        }
        return mutableListOf(this)
    }

    fun ProxyEntity.resolveChain(): MutableList<ProxyEntity> {
        val thisGroup = data.groupsById[groupId]
        val frontProxy = thisGroup?.frontProxy?.let { data.profilesById[it] }
        val landingProxy = thisGroup?.landingProxy?.let { data.profilesById[it] }
        val list = resolveChainInternal()
        if (frontProxy != null) {
            list.add(frontProxy)
        }
        if (landingProxy != null) {
            list.add(0, landingProxy)
        }
        return list
    }

    val extraRules = if (forTest) listOf() else data.rules
    val extraProxies = if (forTest) mapOf() else data.extraProxies
    val buildSelector = data.buildSelector && !forTest && !forExport
    val userDNSRuleList = mutableListOf<DNSRule_DefaultOptions>()
    val domainListDNSDirectForce = mutableListOf<String>()
    val bypassDNSBeans = hashSetOf<AbstractBean>()
    val isVPN = settings.isVpn
    val bind = if (!forTest && settings.allowAccess) "0.0.0.0" else LOCALHOST
    val remoteDns = parseDnsList(settings.remoteDns)
    val directDNS = parseDnsList(settings.directDns)
    val enableDnsRouting = settings.enableDnsRouting
    val useFakeDns = settings.enableFakeDns && !forTest
    val needSniff = settings.trafficSniffing > 0
    val ipv6Mode = if (forTest) IPv6Mode.ENABLE else settings.ipv6Mode

    return MyOptions().apply {
        log = LogOptions().apply {
            level = configLogLevel(settings.logLevel)
        }

        val remoteDnsStrategy = autoDnsDomainStrategy(settings.remoteDomainStrategy, ipv6Mode)
        val directDnsStrategy = autoDnsDomainStrategy(settings.directDomainStrategy, ipv6Mode)
        fun domainResolver(server: String, strategy: String = "") = DomainResolveOptions().apply {
            this.server = server
            if (strategy.isNotEmpty()) this.strategy = strategy
        }

        dns = DNSOptions().apply {
            servers = mutableListOf()
            rules = mutableListOf()
            strategy = remoteDnsStrategy
        }

        inbounds = mutableListOf()

        if (!forTest) {
            if (isVPN) inbounds.add(Inbound_TunOptions().apply {
                type = "tun"
                tag = "tun-in"
                stack = when (settings.tunImplementation) {
                    TunImplementation.GVISOR -> "gvisor"
                    TunImplementation.SYSTEM -> "system"
                    else -> "mixed"
                }
                endpoint_independent_nat = true
                mtu = settings.mtu
                address = buildTunAddresses(ipv6Mode)
            })
            inbounds.add(Inbound_MixedOptions().apply {
                type = "mixed"
                tag = TAG_MIXED
                listen = bind
                listen_port = settings.mixedPort
                users = buildMixedInboundUsers(
                    settings.localProxyAuth,
                    settings.localProxyUser,
                    settings.localProxyPassword,
                )
            })
        }

        outbounds = mutableListOf()
        endpoints = mutableListOf()

        // init routing object
        route = RouteOptions().apply {
            auto_detect_interface = true
            default_domain_resolver = domainResolver("dns-direct", directDnsStrategy)
            final_ = TAG_PROXY
            rules = mutableListOf()
            rule_set = mutableListOf()
        }

        // returns outbound tag
        fun buildChain(
            chainId: Long, entity: ProxyEntity
        ): String {
            val profileList = entity.resolveChain()
            // Stored plugin profiles (incl. inside a chain or as
            // front/landing proxy) fail loudly instead of silently
            // rerouting around the unsupported hop. Checked for the whole
            // chain before building any outbound, so a selector group can
            // skip the profile without leaving a dangling detour.
            profileList.firstOrNull { it.isUnsupportedPlugin() }?.let {
                throw UnsupportedProfileException(it.unsupportedMessage())
            }
            val chainTrafficSet = HashSet<ProxyEntity>().apply {
                plusAssign(profileList)
                add(entity)
            }

            var currentOutbound: SingBoxOption
            lateinit var pastOutbound: SingBoxOption
            var pastEntity: ProxyEntity? = null

            // chainTagOut: v2ray outbound tag for this chain
            var chainTagOut = ""
            val chainTag = "c-$chainId"
            var muxApplied = false

            val defaultServerDomainStrategy = settings.serverDomainStrategy

            profileList.forEachIndexed { index, proxyEntity ->
                val bean = proxyEntity.requireBean()

                // tagOut: v2ray outbound tag for a profile
                // profile2 (in) (global)   tag g-(id)
                // profile1                 tag (chainTag)-(id)
                // profile0 (out)           tag (chainTag)-(id) / single: "proxy"
                var tagOut = "$chainTag-${proxyEntity.id}"

                // needGlobal: can only contain one?
                var needGlobal = false

                // first profile set as global
                if (index == profileList.lastIndex) {
                    needGlobal = true
                    tagOut = "g-" + proxyEntity.id
                    bypassDNSBeans += proxyEntity.requireBean()
                }

                // last profile set as "proxy"
                if (chainId == 0L && index == 0) {
                    tagOut = TAG_PROXY
                }

                // selector human readable name
                if (buildSelector && index == 0) {
                    tagOut = selectorNames.allocate(bean.displayName())
                }


                // chain rules
                if (index > 0) {
                    pastOutbound._hack_config_map["detour"] = tagOut
                } else {
                    // index == 0 means last profile in chain / not chain
                    chainTagOut = tagOut
                }

                // now tagOut is determined
                if (needGlobal) {
                    globalOutbounds[proxyEntity.id]?.let {
                        if (index == 0) chainTagOut = it // single, duplicate chain
                        return@forEachIndexed
                    }
                    globalOutbounds[proxyEntity.id] = tagOut
                }

                currentOutbound = when (bean) {
                        is ConfigBean -> CustomSingBoxOption(bean.config)

                        is ShadowTLSBean -> // before StandardV2RayBean
                            buildSingBoxOutboundShadowTLSBean(bean)

                        is StandardV2RayBean -> // http/trojan/vmess/vless
                            buildSingBoxOutboundStandardV2RayBean(bean)

                        is HysteriaBean ->
                            buildSingBoxOutboundHysteriaBean(bean)

                        is TuicBean ->
                            buildSingBoxOutboundTuicBean(bean)

                        is SOCKSBean ->
                            buildSingBoxOutboundSocksBean(bean)

                        is ShadowsocksBean ->
                            buildSingBoxOutboundShadowsocksBean(bean)

                        is WireGuardBean ->
                            buildSingBoxEndpointWireguardBean(bean)

                        is SSHBean ->
                            buildSingBoxOutboundSSHBean(bean)

                        is AnyTLSBean ->
                            buildSingBoxOutboundAnyTLSBean(bean)

                        else -> throw IllegalStateException("can't reach")
                    }

                // internal mux
                if (!muxApplied) {
                    val muxObj = proxyEntity.singMux()
                    if (muxObj != null && muxObj.enabled) {
                        muxApplied = true
                        currentOutbound._hack_config_map["multiplex"] = muxObj.asMap()
                    }
                }

                currentOutbound.apply {
                    // udp over tcp
                    try {
                        val sUoT = bean.javaClass.getField("sUoT").get(bean)
                        if (sUoT is Boolean && sUoT) {
                            _hack_config_map["udp_over_tcp"] = true
                        }
                    } catch (_: Exception) {
                    }

                    // domain_strategy
                    pastEntity?.requireBean()?.apply {
                        // don't loopback
                        if (defaultServerDomainStrategy != "" && !serverAddress.isIpAddress()) {
                            domainListDNSDirectForce.add("full:$serverAddress")
                        }
                    }
                    if (!forTest && defaultServerDomainStrategy.isNotEmpty()) {
                        _hack_config_map["domain_resolver"] =
                            domainResolver("dns-direct", defaultServerDomainStrategy)
                    }

                    _hack_config_map["tag"] = tagOut

                    _hack_custom_config = bean.customOutboundJson
                }

                bean.finalAddress = bean.serverAddress
                bean.finalPort = bean.serverPort

                if (currentOutbound is Endpoint) {
                    endpoints.add(currentOutbound)
                } else {
                    outbounds.add(currentOutbound)
                }
                pastOutbound = currentOutbound
                pastEntity = proxyEntity
            }

            trafficMap[chainTagOut] = chainTrafficSet.toList()
            return chainTagOut
        }

        // build outbounds
        if (buildSelector) {
            val list = data.selectorProfiles
            list.forEach {
                try {
                    tagMap[it.id] = buildChain(it.id, it)
                } catch (e: UnsupportedProfileException) {
                    // One stored plugin profile must not break connecting
                    // through the rest of a selector group; the selected
                    // profile itself still fails loudly.
                    if (!shouldSkipUnsupportedSelectorProfile(it.id, proxy.id)) throw e
                    Logs.w("Skipping unsupported profile in selector: ${e.message}")
                }
            }
            outbounds.add(0, buildSelectorOutbound(TAG_PROXY, tagMap, proxy.id))
        } else {
            buildChain(0, proxy)
        }
        // build outbounds from route item
        extraProxies.forEach { (key, p) ->
            tagMap[key] = buildChain(key, p)
        }

        // apply user rules
        for (rule in extraRules) {
            if (rule.packages.isNotEmpty()) {
                PackageCache.awaitLoadSync()
            }
            val uidList = rule.packages.map {
                if (!isVPN) {
                    Toast.makeText(
                        SagerNet.application,
                        SagerNet.application.getString(R.string.route_need_vpn, rule.displayName()),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                PackageCache[it]?.takeIf { uid -> uid >= 1000 }
            }.toHashSet().filterNotNull()
            val ruleSets = mutableListOf<RuleSet>()

            val ruleObj = Rule_DefaultOptions().apply {
                if (uidList.isNotEmpty()) {
                    PackageCache.awaitLoadSync()
                    user_id = uidList
                }
                var domainList: List<String>? = null
                if (rule.domains.isNotBlank()) {
                    domainList = rule.domains.listByLineOrComma()
                    makeSingBoxRule(domainList, false)
                }
                if (rule.ip.isNotBlank()) {
                    makeSingBoxRule(rule.ip.listByLineOrComma(), true)
                }

                if (rule_set != null) generateRuleSet(rule_set, ruleSets)

                if (rule.port.isNotBlank()) {
                    port = mutableListOf<Int>()
                    port_range = mutableListOf<String>()
                    rule.port.listByLineOrComma().map {
                        if (it.contains(":")) {
                            port_range.add(it)
                        } else {
                            it.toIntOrNull()?.apply { port.add(this) }
                        }
                    }
                }
                if (rule.sourcePort.isNotBlank()) {
                    source_port = mutableListOf<Int>()
                    source_port_range = mutableListOf<String>()
                    rule.sourcePort.listByLineOrComma().map {
                        if (it.contains(":")) {
                            source_port_range.add(it)
                        } else {
                            it.toIntOrNull()?.apply { source_port.add(this) }
                        }
                    }
                }
                if (rule.network.isNotBlank()) {
                    network = listOf(rule.network)
                }
                if (rule.source.isNotBlank()) {
                    source_ip_cidr = rule.source.listByLineOrComma()
                }
                if (rule.protocol.isNotBlank()) {
                    protocol = rule.protocol.listByLineOrComma()
                }

                fun makeDnsRuleObj(): DNSRule_DefaultOptions {
                    return DNSRule_DefaultOptions().apply {
                        if (uidList.isNotEmpty()) user_id = uidList
                        domainList?.let { makeSingBoxRule(it) }
                    }
                }

                when (rule.outbound) {
                    -1L -> {
                        userDNSRuleList += makeDnsRuleObj().apply { server = "dns-direct" }
                    }

                    0L -> {
                        if (useFakeDns) userDNSRuleList += makeDnsRuleObj().apply {
                            server = "dns-fake"
                            inbound = listOf("tun-in")
                            strategy = "ipv4_only"
                        }
                        userDNSRuleList += makeDnsRuleObj().apply {
                            server = "dns-remote"
                        }
                    }

                    -2L -> {
                        userDNSRuleList += makeDnsRuleObj().apply {
                            action = "predefined"
                            rcode = "NOERROR"
                        }
                    }
                }

                outbound = when (val outId = rule.outbound) {
                    0L -> TAG_PROXY
                    -1L -> TAG_BYPASS
                    -2L -> TAG_BLOCK
                    else -> if (outId == proxy.id) TAG_PROXY else tagMap[outId] ?: ""
                }

                _hack_custom_config = rule.config
            }

            if (!ruleObj.checkEmpty()) {
                if (ruleObj.outbound.isNullOrBlank()) {
                    Toast.makeText(
                        SagerNet.application,
                        "Warning: " + rule.displayName() + ": A non-existent outbound was specified.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    // block 改用新的写法
                    if (ruleObj.outbound == TAG_BLOCK) {
                        ruleObj.outbound = null
                        ruleObj.action = "reject"
                    }
                    route.rules.add(ruleObj)
                    route.rule_set.addAll(ruleSets)
                }
            }
        }

        // 对 rule_set tag 去重
        if (route.rule_set != null) {
            route.rule_set = route.rule_set.distinctBy { it.tag }
        }

        for (freedom in arrayOf(TAG_DIRECT, TAG_BYPASS)) outbounds.add(Outbound().apply {
            tag = freedom
            type = "direct"
        })

        // Bypass Lookup for the first profile
        bypassDNSBeans.forEach {
            var serverAddr = it.serverAddress

            if (it is ConfigBean) {
                var config = mutableMapOf<String, Any>()
                config = gson.fromJson(it.config, config.javaClass)
                config["server"]?.apply {
                    serverAddr = toString()
                }
            }

            if (!serverAddr.isIpAddress()) {
                domainListDNSDirectForce.add("full:${serverAddr}")
            }
        }

        remoteDns.forEach {
            var address = it
            if (address.contains("://")) {
                address = address.substringAfter("://")
            }
            "https://$address".toHttpUrlOrNull()?.apply {
                if (!host.isIpAddress()) {
                    domainListDNSDirectForce.add("full:$host")
                }
            }
        }

        fun addDnsServer(address: String, serverTag: String, resolver: DomainResolveOptions? = null) {
            dns.servers.add(buildDnsServerOptions(address, serverTag, resolver))
        }

        // Dialing without a detour already means direct in the 1.14 DNS
        // transports. Explicitly pointing detour at an empty direct outbound is
        // rejected at runtime ("detour to an empty direct outbound makes no sense").
        addDnsServer("local", "dns-local")

        val directDnsAddress = directDNS.firstOrNull()
            ?: throw Exception("No direct DNS, check your settings!")
        addDnsServer(directDnsAddress, "dns-direct", resolver = domainResolver("dns-local"))

        if (!forTest) {
            val remoteDnsAddress = remoteDns.firstOrNull()
                ?: throw Exception("No remote DNS, check your settings!")
            addDnsServer(remoteDnsAddress, "dns-remote", resolver = domainResolver("dns-direct", directDnsStrategy))
        }

        dns.final_ = if (forTest) "dns-direct" else "dns-remote"

        // dns object user rules
        if (enableDnsRouting) {
            userDNSRuleList.forEach {
                if (!it.checkEmpty()) dns.rules.add(it)
            }
        }

        if (forTest) {
            dns.rules = listOf()
        } else {
            // built-in DNS rules
            route.rules.add(0, Rule_DefaultOptions().apply {
                protocol = listOf("dns")
                action = "hijack-dns"
            })
            route.rules.add(0, Rule_DefaultOptions().apply {
                port = listOf(53)
                action = "hijack-dns"
            })
            if (settings.bypassLanInCore) {
                route.rules.add(Rule_DefaultOptions().apply {
                    outbound = TAG_BYPASS
                    ip_is_private = true
                })
            }
            // block mcast
            route.rules.add(Rule_DefaultOptions().apply {
                ip_cidr = listOf("224.0.0.0/3", "ff00::/8")
                source_ip_cidr = listOf("224.0.0.0/3", "ff00::/8")
                action = "reject"
            })
            // FakeDNS obj
            if (useFakeDns) {
                dns.servers.add(DNSServerOptions().apply {
                    type = "fakeip"
                    tag = "dns-fake"
                    inet4_range = "198.18.0.0/15"
                    inet6_range = "fc00::/18"
                })
                dns.rules.add(DNSRule_DefaultOptions().apply {
                    inbound = listOf("tun-in")
                    server = "dns-fake"
                    disable_cache = true
                    strategy = "ipv4_only"
                })
            }
            // force bypass (always top DNS rule)
            if (domainListDNSDirectForce.isNotEmpty()) {
                dns.rules.add(0, DNSRule_DefaultOptions().apply {
                    makeSingBoxRule(domainListDNSDirectForce.toHashSet().toList())
                    server = "dns-direct"
                })
            }
            if (directDnsStrategy.isNotEmpty()) {
                dns.rules.filterIsInstance<DNSRule_DefaultOptions>().forEach {
                    if (it.server == "dns-direct") it.strategy = directDnsStrategy
                }
            }
            // Legacy inbound sniff/resolve fields were removed in sing-box 1.13.
            // Apply the same actions at the top of the route rule list instead.
            val inboundResolveStrategy = resolveInboundStrategy(settings.resolveDestination, ipv6Mode)
            route.rules.addAll(
                0,
                buildInboundActionRules(
                    inboundTags = listOf("tun-in", TAG_MIXED),
                    needSniff = needSniff,
                    resolveStrategy = inboundResolveStrategy,
                )
            )
        }

        if (!forTest) _hack_custom_config = settings.globalCustomConfig
    }.let {
        val configMap = it.asMap()
        Util.mergeJSON(configMap, proxy.requireBean().customConfigJson)
        ConfigBuildResult(
            gson.toJson(configMap),
            proxy.id,
            trafficMap,
            tagMap,
            if (buildSelector) group?.id ?: -1L else -1L
        )
    }

}

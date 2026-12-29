package io.nekohasekai.sagernet.group

import android.annotation.SuppressLint
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.*
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.http.HttpBean
import io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean
import io.nekohasekai.sagernet.fmt.hysteria.parseHysteria1Json
import io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean
import io.nekohasekai.sagernet.fmt.shadowsocks.parseShadowsocks
import io.nekohasekai.sagernet.fmt.socks.SOCKSBean
import io.nekohasekai.sagernet.fmt.trojan.TrojanBean
import io.nekohasekai.sagernet.fmt.tuic.TuicBean
import io.nekohasekai.sagernet.fmt.v2ray.StandardV2RayBean
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import io.nekohasekai.sagernet.fmt.v2ray.isTLS
import io.nekohasekai.sagernet.fmt.v2ray.setTLS
import io.nekohasekai.sagernet.fmt.wireguard.WireGuardBean
import io.nekohasekai.sagernet.ktx.*
import libcore.Libcore
import moe.matsuri.nb4a.Protocols
import moe.matsuri.nb4a.proxy.anytls.AnyTLSBean
import moe.matsuri.nb4a.proxy.config.ConfigBean
import moe.matsuri.nb4a.utils.Util
import org.ini4j.Ini
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.TypeDescription
import org.yaml.snakeyaml.Yaml
import java.io.StringReader
import androidx.core.net.toUri

@Suppress("EXPERIMENTAL_API_USAGE")
object RawUpdater : GroupUpdater() {

    @SuppressLint("Recycle")
    override suspend fun doUpdate(
        proxyGroup: ProxyGroup,
        subscription: SubscriptionBean,
        userInterface: GroupManager.Interface?,
        byUser: Boolean
    ) {

        val link = subscription.link
        var parseResult: ParseResult
        if (link.startsWith("content://")) {
            val contentText = app.contentResolver.openInputStream(link.toUri())
                ?.bufferedReader()
                ?.readText()

            parseResult = contentText?.let { parseRawDetailed(contentText) }
                ?: throw SubscriptionParseException(ParseFailure.EMPTY_CONTENT)
        } else {

            val response = Libcore.newHttpClient().apply {
                tryLocalProxy()
                tryH3Direct()
                when (DataStore.appTLSVersion) {
                    "1.3" -> restrictedTLS()
                }
            }.newRequest().apply {
                if (DataStore.allowInsecureOnRequest) {
                    allowInsecure()
                }
                setURL(subscription.link)
                setUserAgent(subscription.customUserAgent.takeIf { it.isNotBlank() } ?: USER_AGENT)
            }.execute()
            val content = Util.getStringBox(response.contentString)
            if (content.trimStart().startsWith("<") &&
                content.contains("<html", ignoreCase = true)
            ) {
                // Panel login/error pages must not be treated as subscription data.
                throw SubscriptionUpdateException(UpdateFailureKind.HTML_RESPONSE)
            }
            parseResult = parseRawDetailed(content)

            // Only overwrite traffic info when the panel sent it; a missing
            // header must not erase previously known values.
            val userinfoHeader =
                Util.getStringBox(response.getHeader("Subscription-Userinfo"))
            if (userinfoHeader.isNotBlank()) {
                subscription.subscriptionUserinfo = userinfoHeader
            }
            // Respect the panel-suggested refresh interval when auto-update
            // is enabled (clamped to sane bounds).
            if (subscription.autoUpdate) {
                SubscriptionUserinfo.parseUpdateIntervalMinutes(
                    Util.getStringBox(response.getHeader("profile-update-interval"))
                )?.let { subscription.autoUpdateDelay = it }
            }

            // 修改默认名字
            if (proxyGroup.name?.startsWith("Subscription #") == true) {
                var remoteName = Util.getStringBox(response.getHeader("content-disposition"))
                if (remoteName.isNotBlank()) {
                    remoteName = Util.decodeFilename(remoteName)
                    if (remoteName.isNotBlank()) {
                        proxyGroup.name = remoteName
                    }
                }
            }
        }

        // An empty parse result must never wipe the existing group.
        if (parseResult.proxies.isEmpty()) {
            throw SubscriptionParseException(
                parseResult.failure ?: ParseFailure.NO_USABLE_PROXIES
            )
        }
        var proxies = parseResult.proxies

        val proxiesMap = LinkedHashMap<String, AbstractBean>()
        for (proxy in proxies) {
            var index = 0
            var name = proxy.displayName()
            while (proxiesMap.containsKey(name)) {
                println("Exists name: $name")
                index++
                name = name.replace(" (${index - 1})", "")
                name = "$name ($index)"
                proxy.name = name
            }
            proxiesMap[proxy.displayName()] = proxy
        }
        proxies = proxiesMap.values.toList()

        if (subscription.forceResolve) forceResolve(proxies, proxyGroup.id)

        val exists = SagerDatabase.proxyDao.getByGroup(proxyGroup.id)
        val duplicate = ArrayList<String>()
        if (subscription.deduplication) {
            Logs.d("Before deduplication: ${proxies.size}")
            val uniqueProxies = LinkedHashSet<Protocols.Deduplication>()
            val uniqueNames = HashMap<Protocols.Deduplication, String>()
            for (_proxy in proxies) {
                val proxy = Protocols.Deduplication(_proxy, _proxy.javaClass.toString())
                if (!uniqueProxies.add(proxy)) {
                    val index = uniqueProxies.indexOf(proxy)
                    if (uniqueNames.containsKey(proxy)) {
                        val name = uniqueNames[proxy]!!.replace(" ($index)", "")
                        if (name.isNotBlank()) {
                            duplicate.add("$name ($index)")
                            uniqueNames[proxy] = ""
                        }
                    }
                    duplicate.add(_proxy.displayName() + " ($index)")
                } else {
                    uniqueNames[proxy] = _proxy.displayName()
                }
            }
            uniqueProxies.retainAll(uniqueNames.keys)
            proxies = uniqueProxies.toList().map { it.bean }
        }

        Logs.d("New profiles: ${proxies.size}")

        val nameMap = proxies.associateBy { bean ->
            bean.displayName()
        }

        Logs.d("Unique profiles: ${nameMap.size}")

        val toDelete = ArrayList<ProxyEntity>()
        val toReplace = exists.mapNotNull { entity ->
            val name = entity.displayName()
            if (nameMap.contains(name)) name to entity else let {
                toDelete.add(entity)
                null
            }
        }.toMap()

        Logs.d("toDelete profiles: ${toDelete.size}")
        Logs.d("toReplace profiles: ${toReplace.size}")

        val toUpdate = ArrayList<ProxyEntity>()
        val added = mutableListOf<String>()
        val updated = mutableMapOf<String, String>()
        val deleted = toDelete.map { it.displayName() }

        var userOrder = 1L
        var changed = toDelete.size
        // All writes land atomically: a failure mid-update keeps the old group.
        SagerDatabase.instance.runInTransaction {
        for ((name, bean) in nameMap.entries) {
            if (toReplace.contains(name)) {
                val entity = toReplace[name]!!
                val existsBean = entity.requireBean()
                // 更新订阅，保留自定义覆写设置
                bean.customOutboundJson = existsBean.customOutboundJson
                bean.customConfigJson = existsBean.customConfigJson
                when {
                    existsBean != bean -> {
                        changed++
                        entity.putBean(bean)
                        toUpdate.add(entity)
                        updated[entity.displayName()] = name

                        Logs.d("Updated profile: $name")
                    }

                    entity.userOrder != userOrder -> {
                        entity.putBean(bean)
                        toUpdate.add(entity)
                        entity.userOrder = userOrder

                        Logs.d("Reordered profile: $name")
                    }

                    else -> {
                        Logs.d("Ignored profile: $name")
                    }
                }
            } else {
                changed++
                SagerDatabase.proxyDao.addProxy(
                    ProxyEntity(
                        groupId = proxyGroup.id, userOrder = userOrder
                    ).apply {
                        putBean(bean)
                    })
                added.add(name)
                Logs.d("Inserted profile: $name")
            }
            userOrder++
        }

        SagerDatabase.proxyDao.updateProxy(toUpdate).also {
            Logs.d("Updated profiles: $it")
        }

        SagerDatabase.proxyDao.deleteProxy(toDelete).also {
            Logs.d("Deleted profiles: $it")
        }

        val existCount = SagerDatabase.proxyDao.countByGroup(proxyGroup.id).toInt()

        if (existCount != proxies.size) {
            Logs.e("Exist profiles: $existCount, new profiles: ${proxies.size}")
        }

        subscription.lastUpdated = (System.currentTimeMillis() / 1000).toInt()
        SagerDatabase.groupDao.updateGroup(proxyGroup)
        }

        // If the selected proxy was deleted by this update, move the
        // selection to the first remaining proxy instead of leaving a
        // dangling id that fails at connect time.
        if (DataStore.selectedProxy != 0L &&
            toDelete.any { it.id == DataStore.selectedProxy }
        ) {
            val firstRemaining = SagerDatabase.proxyDao
                .getByGroup(proxyGroup.id).firstOrNull()
            DataStore.selectedProxy = firstRemaining?.id ?: 0L
            Logs.d("Selected proxy deleted by update; selection moved to ${DataStore.selectedProxy}")
        }
        finishUpdate(proxyGroup)

        userInterface?.onUpdateSuccess(
            proxyGroup, changed, added, updated, deleted, duplicate,
            parseResult.skipped, parseResult.warnings, parseResult.total, byUser
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun parseRaw(text: String, fileName: String = ""): List<AbstractBean>? =
        parseRawDetailed(text, fileName).proxies.takeIf { it.isNotEmpty() }

    suspend fun parseRawDetailed(
        text: String,
        fileName: String = "",
    ): ParseResult = parseRawInternal(text, fileName, 0)

    private val clashProxiesKey = Regex("""(?m)^\s*"?proxies"?\s*:""")

    private suspend fun parseRawInternal(
        text: String,
        fileName: String,
        depth: Int,
    ): ParseResult {
        if (text.isBlank()) {
            return ParseResult(emptyList(), failure = ParseFailure.EMPTY_CONTENT)
        }
        if (clashProxiesKey.containsMatchIn(text)) {
            // clash & meta
            parseClashYaml(text)?.let { result ->
                if (result.proxies.isNotEmpty() || result.skipped.isNotEmpty() || result.failure != null) return result
            }
        } else if (text.contains("[Interface]")) {
            // wireguard
            try {
                val (beans, skipped) = parseWireGuard(text).map {
                    if (fileName.isNotBlank()) it.name = fileName.removeSuffix(".conf")
                    it
                }.splitUsableProxies()
                if (beans.isNotEmpty()) return ParseResult(beans, skipped)
            } catch (e: Exception) {
                Logs.w(e)
            }
        }

        var sawJson = false
        try {
            val json = JSONTokener(text).nextValue()
            sawJson = json is JSONObject || json is JSONArray
            if (sawJson) {
                val result = parseJSONDetailed(json)
                if (result.proxies.isNotEmpty() || result.skipped.isNotEmpty() || result.failure != null) return result
            }
        } catch (ignored: Exception) {
        }

        try {
            val decoded = text.decodeBase64UrlSafe()
            // A base64-wrapped YAML/JSON subscription gets one full retry.
            if (depth == 0 && (clashProxiesKey.containsMatchIn(decoded) ||
                    decoded.trimStart().startsWith("{") ||
                    decoded.trimStart().startsWith("["))
            ) {
                val retried = parseRawInternal(decoded, fileName, depth + 1)
                if (retried.proxies.isNotEmpty() || retried.failure != null) return retried
            }
            val decodedResult = parseProxiesDetailed(decoded)
            if (decodedResult.proxies.isNotEmpty()) return decodedResult
        } catch (e: SubscriptionFoundException) {
            throw e
        } catch (e: Exception) {
            Logs.w(e)
        }

        val result = try {
            parseProxiesDetailed(text)
        } catch (e: SubscriptionFoundException) {
            throw e
        } catch (ignored: Exception) {
            ParseResult(emptyList())
        }
        if (result.proxies.isNotEmpty()) return result
        return result.copy(
            failure = when {
                result.skipped.isNotEmpty() -> ParseFailure.NO_USABLE_PROXIES
                sawJson -> ParseFailure.UNRECOGNIZED_FORMAT
                else -> ParseFailure.UNRECOGNIZED_FORMAT
            }
        )
    }

    private fun Any?.yamlStr(): String? = this?.toString()

    private fun Any?.yamlInt(): Int? = when (this) {
        is Number -> toInt()
        is String -> trim().toIntOrNull()
        else -> null
    }

    private fun Any?.yamlBool(): Boolean = when (this) {
        is Boolean -> this
        is Number -> toInt() != 0
        is String -> lowercase() in setOf("true", "yes", "1", "on")
        else -> false
    }

    /**
     * Parses a Clash/mihomo YAML document. Returns null when the document
     * itself is unusable (caller falls through to other formats); individual
     * bad entries are skipped with a reason, never fatal to the whole
     * subscription.
     */
    @Suppress("UNCHECKED_CAST")
    private fun parseClashYaml(text: String): ParseResult? {
        val yaml = try {
            Yaml(LoaderOptions().apply {
                // Airport configs lean heavily on anchors; SnakeYAML's
                // default cap of 50 aliases rejects them wholesale.
                maxAliasesForCollections = 1000
            }).apply {
                addTypeDescription(TypeDescription(String::class.java, "str"))
            }.loadAs(text, Map::class.java)
        } catch (e: Exception) {
            Logs.w(e)
            return null
        } ?: return null

        val globalClientFingerprint = yaml["global-client-fingerprint"]?.toString() ?: ""
        val proxyList = yaml["proxies"] as? List<Map<String, Any?>> ?: run {
            Logs.w("Clash YAML without a proxies list")
            return ParseResult(emptyList(), failure = ParseFailure.UNRECOGNIZED_FORMAT)
        }

        val proxies = mutableListOf<AbstractBean>()
        val skipped = mutableListOf<SkippedProxy>()
        val warnings = mutableListOf<ParseWarning>()
        for ((index, proxy) in proxyList.withIndex()) {
            try {
                val (bean, reason) = parseClashProxy(proxy)
                if (bean != null) {
                    proxies.add(bean)
                    if (proxy.containsKey("dialer-proxy") &&
                        ParseWarning.DIALER_PROXY_IGNORED !in warnings
                    ) {
                        warnings.add(ParseWarning.DIALER_PROXY_IGNORED)
                    }
                } else {
                    skipped.add(
                        SkippedProxy(
                            index + 1, proxy["name"].yamlStr(),
                            reason ?: SkipReason.MALFORMED_ENTRY
                        )
                    )
                }
            } catch (e: Exception) {
                skipped.add(
                    SkippedProxy(
                        index + 1, proxy["name"].yamlStr(), SkipReason.MALFORMED_ENTRY
                    )
                )
                Logs.w("Skipped malformed Clash proxy ${proxy["name"]}: ${e.message}")
            }
        }
        if (skipped.isNotEmpty()) {
            Logs.w("Clash YAML: skipped ${skipped.size} of ${proxyList.size} proxies")
        }

        // Drop unusable entries before defaults are applied: defaults
        // (127.0.0.1, port 1080) would mask the missing fields.
        val (usable, unusableSkips) = proxies.splitUsableProxies()

        // Fix ent
        usable.forEach {
            it.initializeDefaultValues()
            if (it is StandardV2RayBean) {
                // 1. SNI
                if (it.isTLS() && it.sni.isNullOrBlank() && !it.host.isNullOrBlank() && !it.host.isIpAddress()) {
                    it.sni = it.host
                }
                // 2. globalClientFingerprint
                if (!it.realityPubKey.isNullOrBlank() && it.utlsFingerprint.isNullOrBlank()) {
                    it.utlsFingerprint = globalClientFingerprint
                    if (it.utlsFingerprint.isNullOrBlank()) it.utlsFingerprint = "chrome"
                }
            }
        }
        val allSkipped = skipped + unusableSkips
        return ParseResult(
            proxies = usable,
            skipped = allSkipped,
            failure = if (usable.isEmpty()) ParseFailure.NO_USABLE_PROXIES else null,
            warnings = warnings,
        )
    }

    /**
     * Returns the parsed bean, or null plus the reason the entry must be
     * skipped (unknown type, missing field, unmappable transport).
     */
    @Suppress("UNCHECKED_CAST")
    private fun parseClashProxy(
        proxy: Map<String, Any?>
    ): Pair<AbstractBean?, SkipReason?> {
        // Plugin types are recognized only to be skipped and counted.
        when (proxy["type"].yamlStr()) {
            "mieru", "naive", "trojan-go" ->
                return null to SkipReason.UNSUPPORTED_PLUGIN
            "hysteria" -> {
                val protocol = proxy["protocol"].yamlStr()
                if (!protocol.isNullOrBlank() && protocol != "udp") {
                    return null to SkipReason.UNSUPPORTED_PLUGIN
                }
            }
        }
        // Note: YAML numbers parsed as "Long"
        val bean = when (proxy["type"].yamlStr()) {
            "socks5" -> SOCKSBean().apply {
                serverAddress = proxy["server"].yamlStr() ?: return null to SkipReason.MISSING_FIELD
                serverPort = proxy["port"].yamlInt() ?: return null to SkipReason.MISSING_FIELD
                username = proxy["username"].yamlStr()
                password = proxy["password"].yamlStr()
                name = proxy["name"].yamlStr()
            }

            "http" -> HttpBean().apply {
                serverAddress = proxy["server"].yamlStr() ?: return null to SkipReason.MISSING_FIELD
                serverPort = proxy["port"].yamlInt() ?: return null to SkipReason.MISSING_FIELD
                username = proxy["username"].yamlStr()
                password = proxy["password"].yamlStr()
                setTLS(proxy["tls"].yamlBool())
                sni = proxy["sni"].yamlStr()
                name = proxy["name"].yamlStr()
                allowInsecure = proxy["skip-cert-verify"].yamlBool()
            }

            "ss" -> {
                val ssPlugin = mutableListOf<String>()
                if (proxy.contains("plugin")) {
                    val opts = proxy["plugin-opts"] as? Map<String, Any?> ?: emptyMap()
                    when (proxy["plugin"].yamlStr()) {
                        "obfs" -> {
                            ssPlugin.apply {
                                add("obfs-local")
                                add("obfs=" + (opts["mode"].yamlStr() ?: ""))
                                add("obfs-host=" + (opts["host"].yamlStr() ?: ""))
                            }
                        }

                        "v2ray-plugin" -> {
                            ssPlugin.apply {
                                add("v2ray-plugin")
                                add("mode=" + (opts["mode"].yamlStr() ?: ""))
                                if (opts["tls"].yamlBool()) add("tls")
                                add("host=" + (opts["host"].yamlStr() ?: ""))
                                add("path=" + (opts["path"].yamlStr() ?: ""))
                                if (opts["mux"].yamlBool()) add("mux=8")
                            }
                        }
                    }
                }
                ShadowsocksBean().apply {
                    serverAddress = proxy["server"].yamlStr() ?: return null to SkipReason.MISSING_FIELD
                    serverPort = proxy["port"].yamlInt() ?: return null to SkipReason.MISSING_FIELD
                    password = proxy["password"].yamlStr()
                    method = clashCipher(proxy["cipher"].yamlStr() ?: return null to SkipReason.MISSING_FIELD)
                    plugin = ssPlugin.joinToString(";")
                    sUoT = proxy["udp-over-tcp"].yamlBool()
                    name = proxy["name"].yamlStr()
                }
            }

            "vmess", "vless", "trojan" -> {
                val bean = when (proxy["type"].yamlStr()) {
                    "vmess" -> VMessBean()
                    "vless" -> VMessBean().apply {
                        alterId = -1 // make it VLESS
                        packetEncoding = 2 // clash meta default XUDP
                    }

                    "trojan" -> TrojanBean().apply {
                        security = "tls"
                    }

                    else -> return null to SkipReason.UNKNOWN_PROTOCOL
                }

                bean.serverAddress = proxy["server"].yamlStr() ?: return null to SkipReason.MISSING_FIELD
                bean.serverPort = proxy["port"].yamlInt() ?: return null to SkipReason.MISSING_FIELD

                // Transports/encryption the sing-box core cannot map:
                // skip explicitly instead of importing a dead node.
                val network = proxy["network"].yamlStr()
                if (network == "xhttp" || network == "splithttp") return null to SkipReason.UNSUPPORTED_TRANSPORT
                if (proxy["encryption"].yamlStr()?.contains("mlkem") == true) return null to SkipReason.UNSUPPORTED_TRANSPORT

                for (opt in proxy) {
                    when (opt.key) {
                        "name" -> bean.name = opt.value.yamlStr()
                        "password" -> if (bean is TrojanBean) bean.password = opt.value.yamlStr()

                        "uuid" -> if (bean is VMessBean) bean.uuid = opt.value.yamlStr()

                        "alterId" -> if (bean is VMessBean && !bean.isVLESS) bean.alterId =
                            opt.value.yamlInt()

                        "cipher" -> if (bean is VMessBean && !bean.isVLESS) bean.encryption =
                            opt.value.yamlStr()

                        "flow" -> if (bean is VMessBean && bean.isVLESS) {
                            opt.value.yamlStr()?.let {
                                if (it.contains("xtls-rprx-vision")) {
                                    bean.encryption = "xtls-rprx-vision"
                                }
                            }
                        }

                        "packet-encoding" -> if (bean is VMessBean) {
                            bean.packetEncoding = when (opt.value.yamlStr()) {
                                "packetaddr" -> 1
                                "xudp" -> 2
                                else -> 0
                            }
                        }

                        "tls" -> if (bean is VMessBean) {
                            bean.security = if (opt.value.yamlBool()) "tls" else ""
                        }

                        "servername", "sni" -> bean.sni = opt.value.yamlStr()

                        "alpn" -> bean.alpn =
                            (opt.value as? List<Any>)?.joinToString("\n")

                        "skip-cert-verify" -> bean.allowInsecure = opt.value.yamlBool()

                        "client-fingerprint" -> bean.utlsFingerprint = opt.value.yamlStr()

                        "reality-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (realityOpt in it) {
                                bean.security = "tls"

                                when (realityOpt.key) {
                                    "public-key" -> bean.realityPubKey =
                                        realityOpt.value.yamlStr()

                                    "short-id" -> bean.realityShortId =
                                        realityOpt.value.yamlStr()
                                }
                            }
                        }

                        "network" -> {
                            when (opt.value.yamlStr()) {
                                "h2", "http" -> bean.type = "http"
                                "ws", "grpc" -> bean.type = opt.value.yamlStr()
                            }
                        }

                        "ws-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (wsOpt in it) {
                                when (wsOpt.key) {
                                    "headers" -> (wsOpt.value as? Map<Any, Any?>)?.forEach { (key, value) ->
                                        when (key.toString().lowercase()) {
                                            "host" -> {
                                                bean.host = value.yamlStr()
                                            }
                                        }
                                    }

                                    "path" -> {
                                        bean.path = wsOpt.value.yamlStr()
                                    }

                                    "max-early-data" -> {
                                        bean.wsMaxEarlyData = wsOpt.value.yamlInt()
                                    }

                                    "early-data-header-name" -> {
                                        bean.earlyDataHeaderName = wsOpt.value.yamlStr()
                                    }

                                    "v2ray-http-upgrade" -> {
                                        if (wsOpt.value.yamlBool()) {
                                            bean.type = "httpupgrade"
                                        }
                                    }
                                }
                            }
                        }

                        "h2-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (h2Opt in it) {
                                when (h2Opt.key) {
                                    "host" -> bean.host =
                                        (h2Opt.value as? List<Any>)?.joinToString("\n")

                                    "path" -> bean.path = h2Opt.value.yamlStr()
                                }
                            }
                        }

                        "http-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (httpOpt in it) {
                                when (httpOpt.key) {
                                    "path" -> bean.path =
                                        (httpOpt.value as? List<Any>)?.joinToString("\n")

                                    "headers" -> {
                                        (httpOpt.value as? Map<Any, List<Any>>)?.forEach { (key, value) ->
                                            when (key.toString().lowercase()) {
                                                "host" -> {
                                                    bean.host = value.joinToString("\n")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "grpc-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (grpcOpt in it) {
                                when (grpcOpt.key) {
                                    "grpc-service-name" -> bean.path = grpcOpt.value.yamlStr()
                                }
                            }
                        }

                        "smux" -> (opt.value as? Map<String, Any?>)?.also {
                            for (smuxOpt in it) {
                                when (smuxOpt.key) {
                                    "enabled" -> bean.enableMux = smuxOpt.value.yamlBool()

                                    "protocol" -> bean.muxType =
                                        when (smuxOpt.value.yamlStr()) {
                                            "smux" -> 1
                                            "yamux" -> 2
                                            else -> 0
                                        }

                                    "max-streams" -> bean.muxConcurrency =
                                        smuxOpt.value.yamlInt() ?: bean.muxConcurrency

                                    "padding" -> bean.muxPadding = smuxOpt.value.yamlBool()
                                }
                            }
                        }

                        "ech-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (echOpt in it) {
                                when (echOpt.key) {
                                    "enable" -> bean.enableECH = echOpt.value.yamlBool()

                                    // Upstream #1174: the config payload was
                                    // silently dropped, leaving ECH enabled
                                    // but empty.
                                    "config" -> bean.echConfig = echOpt.value.yamlStr()
                                }
                            }
                        }

                        "certificate" -> bean.certificates = opt.value.yamlStr()
                    }
                }
                bean
            }

            "anytls" -> {
                val bean = AnyTLSBean()
                for (opt in proxy) {
                    if (opt.value == null) continue
                    when (opt.key.replace("_", "-")) {
                        "name" -> bean.name = opt.value.toString()
                        "server" -> bean.serverAddress = opt.value.toString()
                        "port" -> bean.serverPort = opt.value.yamlInt()
                        "password" -> bean.password = opt.value.toString()
                        "client-fingerprint" -> bean.utlsFingerprint = opt.value.yamlStr()

                        "sni" -> bean.sni = opt.value.toString()
                        "skip-cert-verify" -> bean.allowInsecure = opt.value.yamlBool()

                        "ca", "ca-str", "certificate" -> bean.certificates =
                            opt.value.toString()

                        "ech-opts" -> (opt.value as? Map<String, Any?>)?.also {
                            for (echOpt in it) {
                                when (echOpt.key) {
                                    "enable" -> if (!echOpt.value.yamlBool()) {
                                        bean.echConfig = ""
                                    }

                                    "config" -> bean.echConfig = echOpt.value.yamlStr()
                                }
                            }
                        }

                        "alpn" -> {
                            val alpn = (opt.value as? (List<String>))
                            bean.alpn = alpn?.joinToString("\n")
                        }
                    }
                }
                bean
            }

            "hysteria" -> {
                val bean = HysteriaBean()
                bean.protocolVersion = 1
                var hopPorts = ""
                for (opt in proxy) {
                    if (opt.value == null) continue
                    when (opt.key.replace("_", "-")) {
                        "name" -> bean.name = opt.value.toString()
                        "server" -> bean.serverAddress = opt.value.toString()
                        "port" -> bean.serverPorts = opt.value.toString()
                        "ports" -> hopPorts = opt.value.toString()

                        "obfs" -> bean.obfuscation = opt.value.toString()

                        "auth-str" -> {
                            bean.authPayloadType = HysteriaBean.TYPE_STRING
                            bean.authPayload = opt.value.toString()
                        }

                        "sni" -> bean.sni = opt.value.toString()

                        "skip-cert-verify" -> bean.allowInsecure = opt.value.yamlBool()

                        "ca", "ca-str" -> bean.caText = opt.value.toString()

                        "hop-interval" -> bean.hopInterval =
                            opt.value.yamlInt() ?: bean.hopInterval

                        "up" -> bean.uploadMbps =
                            opt.value.toString().substringBefore(" ").toIntOrNull()
                                ?: 100

                        "down" -> bean.downloadMbps =
                            opt.value.toString().substringBefore(" ").toIntOrNull()
                                ?: 100

                        "recv-window-conn" -> bean.connectionReceiveWindow =
                            opt.value.yamlInt() ?: 0

                        "recv-window" -> bean.streamReceiveWindow =
                            opt.value.yamlInt() ?: 0

                        "disable-mtu-discovery" -> bean.disableMtuDiscovery =
                            opt.value.yamlBool()

                        "alpn" -> {
                            val alpn = (opt.value as? (List<String>))
                            bean.alpn = alpn?.joinToString("\n") ?: "h3"
                        }
                    }
                }
                if (hopPorts.isNotBlank()) {
                    bean.serverPorts = hopPorts
                }
                bean
            }

            "hysteria2" -> {
                // sing-box only implements the salamander obfuscation;
                // anything else would import as a dead node.
                val obfsType = proxy["obfs"].yamlStr()
                if (!obfsType.isNullOrBlank() && obfsType != "salamander") {
                    return null to SkipReason.UNSUPPORTED_TRANSPORT
                }
                val bean = HysteriaBean()
                bean.protocolVersion = 2
                var hopPorts = ""
                for (opt in proxy) {
                    if (opt.value == null) continue
                    when (opt.key.replace("_", "-")) {
                        "name" -> bean.name = opt.value.toString()
                        "server" -> bean.serverAddress = opt.value.toString()
                        "port" -> bean.serverPorts = opt.value.toString()
                        "ports" -> hopPorts = opt.value.toString()

                        "obfs-password" -> bean.obfuscation = opt.value.toString()

                        "password" -> bean.authPayload = opt.value.toString()

                        "sni" -> bean.sni = opt.value.toString()

                        "skip-cert-verify" -> bean.allowInsecure = opt.value.yamlBool()

                        "ca", "ca-str" -> bean.caText = opt.value.toString()

                        "hop-interval" -> bean.hopInterval =
                            opt.value.yamlInt() ?: bean.hopInterval

                        "up" -> bean.uploadMbps =
                            opt.value.toString().substringBefore(" ").toIntOrNull() ?: 0

                        "down" -> bean.downloadMbps =
                            opt.value.toString().substringBefore(" ").toIntOrNull() ?: 0
                    }
                }
                if (hopPorts.isNotBlank()) {
                    bean.serverPorts = hopPorts
                }
                bean
            }

            "tuic" -> {
                val bean = TuicBean()
                var ip = ""
                for (opt in proxy) {
                    if (opt.value == null) continue
                    when (opt.key.replace("_", "-")) {
                        "name" -> bean.name = opt.value.toString()
                        "server" -> bean.serverAddress = opt.value.toString()
                        "ip" -> ip = opt.value.toString()
                        "port" -> bean.serverPort = opt.value.yamlInt()

                        "token" -> {
                            bean.protocolVersion = 4
                            bean.token = opt.value.toString()
                        }

                        "uuid" -> bean.uuid = opt.value.toString()

                        "password" -> bean.token = opt.value.toString()

                        "skip-cert-verify" -> bean.allowInsecure = opt.value.yamlBool()

                        "disable-sni" -> bean.disableSNI = opt.value.yamlBool()

                        "reduce-rtt" -> bean.reduceRTT = opt.value.yamlBool()

                        "sni" -> bean.sni = opt.value.toString()

                        "ca", "ca-str" -> bean.caText = opt.value.toString()

                        "mtu" -> bean.mtu = opt.value.yamlInt() ?: bean.mtu

                        "alpn" -> {
                            val alpn = (opt.value as? (List<String>))
                            bean.alpn = alpn?.joinToString("\n")
                        }

                        "congestion-controller" -> bean.congestionController =
                            opt.value.toString()

                        "udp-relay-mode" -> bean.udpRelayMode = opt.value.toString()

                    }
                }
                if (ip.isNotBlank()) {
                    bean.serverAddress = ip
                    if (bean.sni.isNullOrBlank() && !bean.serverAddress.isNullOrBlank() && !bean.serverAddress.isIpAddress()) {
                        bean.sni = bean.serverAddress
                    }
                }
                bean
            }

            else -> null
        }
        return bean to if (bean == null) SkipReason.UNKNOWN_PROTOCOL else null
    }
    fun clashCipher(cipher: String): String {
        return when (cipher) {
            "dummy" -> "none"
            else -> cipher
        }
    }

    fun parseWireGuard(conf: String): List<WireGuardBean> {
        val ini = Ini().apply {
            // Without multi-section mode ini4j merges repeated [Peer]
            // sections and silently drops all but one peer.
            config.isMultiSection = true
            load(StringReader(conf))
        }
        val iface = ini["Interface"] ?: error("Missing 'Interface' selection")
        val bean = WireGuardBean().applyDefaultValues()
        val localAddresses = iface.getAll("Address")
        if (localAddresses.isNullOrEmpty()) error("Empty address in 'Interface' selection")
        bean.localAddress = localAddresses.flatMap { it.split(",") }.joinToString("\n")
        bean.privateKey = iface["PrivateKey"]
        iface["MTU"]?.toIntOrNull()?.let { bean.mtu = it }
        val peers = ini.getAll("Peer")
        if (peers.isNullOrEmpty()) error("Missing 'Peer' selections")
        val beans = mutableListOf<WireGuardBean>()
        for (peer in peers) {
            val endpoint = peer["Endpoint"]
            if (endpoint.isNullOrBlank() || !endpoint.contains(":")) {
                continue
            }

            val peerBean = bean.clone()
            peerBean.serverAddress = endpoint.substringBeforeLast(":")
            peerBean.serverPort = endpoint.substringAfterLast(":").toIntOrNull() ?: continue
            peerBean.peerPublicKey = peer["PublicKey"] ?: continue
            peerBean.peerPreSharedKey = peer["PresharedKey"]
            peer["Reserved"]?.let { peerBean.reserved = it }
            beans.add(peerBean.applyDefaultValues())
        }
        if (beans.isEmpty()) error("Empty available peer list")
        return beans
    }

    fun parseJSON(json: Any): List<AbstractBean> = parseJSONDetailed(json).proxies

    /**
     * The pre-1.14 sing-box DNS server format (`address` field) was removed
     * in sing-box 1.14; subscriptions generated from old templates fail
     * wholesale in current cores. Detect it so the user gets an actionable
     * message instead of a core error dump.
     */
    private fun hasLegacyDnsFormat(json: JSONObject): Boolean {
        val servers = json.optJSONObject("dns")?.optJSONArray("servers") ?: return false
        for (i in 0 until servers.length()) {
            val server = servers.optJSONObject(i) ?: continue
            if (server.has("address")) return true
        }
        return false
    }

    fun parseJSONDetailed(json: Any): ParseResult {
        if (json is JSONObject) {
            when {
                json.has("server") && (json.has("up") || json.has("up_mbps")) -> {
                    val (usable, skipped) =
                        listOf(json.parseHysteria1Json()).splitUsableProxies()
                    return ParseResult(usable, skipped)
                }

                json.has("servers") && json.optJSONArray("servers") != null -> {
                    // SIP008: {"version":1,"servers":[{server,server_port,
                    // password,method,plugin,plugin_opts,remarks}]}.
                    val servers = json.getJSONArray("servers")
                    val beans = mutableListOf<AbstractBean>()
                    val skipped = mutableListOf<SkippedProxy>()
                    for (i in 0 until servers.length()) {
                        val server = servers.optJSONObject(i)
                        if (server == null) {
                            skipped.add(
                                SkippedProxy(i + 1, null, SkipReason.MALFORMED_ENTRY)
                            )
                            continue
                        }
                        val bean = ShadowsocksBean().apply {
                            serverAddress = server.getStr("server")
                            serverPort = server.optInt("server_port", 0).takeIf { it > 0 }
                            password = server.getStr("password")
                            method = server.getStr("method")?.let { clashCipher(it) }
                            name = server.getStr("remarks")
                            val pluginName = server.getStr("plugin")
                            if (!pluginName.isNullOrBlank()) {
                                val opts = server.getStr("plugin_opts")
                                plugin = if (opts.isNullOrBlank()) {
                                    pluginName
                                } else {
                                    "$pluginName;$opts"
                                }
                            }
                        }
                        val reason = bean.unusableReason()
                        if (reason == null) {
                            beans.add(bean.applyDefaultValues())
                        } else {
                            skipped.add(SkippedProxy(i + 1, bean.name, reason))
                        }
                    }
                    return ParseResult(
                        beans, skipped,
                        failure = if (beans.isEmpty()) {
                            ParseFailure.NO_USABLE_PROXIES
                        } else {
                            null
                        },
                    )
                }

                json.has("method") -> {
                    val (usable, skipped) =
                        listOf(json.parseShadowsocks()).splitUsableProxies()
                    return ParseResult(usable, skipped)
                }

                json.has("remote_addr") -> {
                    // Trojan-Go plugin config: recognized only to be
                    // skipped and counted, credentials are not parsed.
                    return ParseResult(
                        emptyList(),
                        listOf(SkippedProxy(1, null, SkipReason.UNSUPPORTED_PLUGIN)),
                    )
                }

                json.has("outbounds") -> {
                    val legacyDns = hasLegacyDnsFormat(json)
                    val beans = json.getJSONArray("outbounds")
                        .filterIsInstance<JSONObject>()
                        .mapNotNull {
                            val ty = it.getStr("type")
                            if (ty == null || ty == "" ||
                                ty == "dns" || ty == "block" || ty == "direct" || ty == "selector" || ty == "urltest"
                            ) {
                                null
                            } else {
                                it
                            }
                        }.map {
                            ConfigBean().apply {
                                applyDefaultValues()
                                type = 1
                                config = it.toStringPretty()
                                name = it.getStr("tag")
                            }
                        }
                    return if (beans.isEmpty() && legacyDns) {
                        ParseResult(emptyList(), failure = ParseFailure.LEGACY_DNS_FORMAT)
                    } else {
                        ParseResult(
                            beans,
                            warnings = if (legacyDns) {
                                listOf(ParseWarning.LEGACY_DNS_IGNORED)
                            } else {
                                emptyList()
                            },
                            failure = if (beans.isEmpty()) {
                                ParseFailure.NO_USABLE_PROXIES
                            } else {
                                null
                            },
                        )
                    }
                }

                json.has("server") && json.has("server_port") -> {
                    val (usable, skipped) = listOf(
                        ConfigBean().applyDefaultValues().apply {
                            type = 1
                            config = json.toStringPretty()
                        }
                    ).splitUsableProxies()
                    return ParseResult(usable, skipped)
                }

                else -> {
                    return ParseResult(
                        emptyList(),
                        failure = if (hasLegacyDnsFormat(json)) {
                            ParseFailure.LEGACY_DNS_FORMAT
                        } else {
                            ParseFailure.UNRECOGNIZED_FORMAT
                        },
                    )
                }
            }
        }

        json as JSONArray
        val proxies = ArrayList<AbstractBean>()
        val skipped = ArrayList<SkippedProxy>()
        val warnings = ArrayList<ParseWarning>()
        json.forEach { index, it ->
            if (isJsonObjectValid(it)) {
                val element = parseJSONDetailed(it)
                proxies.addAll(element.proxies)
                skipped.addAll(element.skipped)
                warnings.addAll(element.warnings)
                if (element.proxies.isEmpty() && element.skipped.isEmpty()) {
                    skipped.add(
                        SkippedProxy(index + 1, null, SkipReason.UNKNOWN_PROTOCOL)
                    )
                }
            } else {
                skipped.add(SkippedProxy(index + 1, null, SkipReason.MALFORMED_ENTRY))
            }
        }
        proxies.forEach { it.initializeDefaultValues() }
        val (usable, unusableSkips) = proxies.splitUsableProxies()
        return ParseResult(
            proxies = usable,
            skipped = skipped + unusableSkips,
            failure = if (usable.isEmpty()) ParseFailure.NO_USABLE_PROXIES else null,
            warnings = warnings.distinct(),
        )
    }

}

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
import io.nekohasekai.sagernet.fmt.trojan_go.parseTrojanGo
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
        var proxies: List<AbstractBean>
        if (link.startsWith("content://")) {
            val contentText = app.contentResolver.openInputStream(link.toUri())
                ?.bufferedReader()
                ?.readText()

            proxies = contentText?.let { parseRaw(contentText) }
                ?: error(app.getString(R.string.no_proxies_found_in_subscription))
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
                error(app.getString(R.string.subscription_html_response))
            }
            proxies = parseRaw(content)
                ?: error(app.getString(R.string.no_proxies_found))

            subscription.subscriptionUserinfo =
                Util.getStringBox(response.getHeader("Subscription-Userinfo"))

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
        if (proxies.isEmpty()) {
            error(app.getString(R.string.no_proxies_found_in_subscription))
        }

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
        finishUpdate(proxyGroup)

        userInterface?.onUpdateSuccess(
            proxyGroup, changed, added, updated, deleted, duplicate, byUser
        )
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun parseRaw(text: String, fileName: String = ""): List<AbstractBean>? =
        parseRawInternal(text, fileName, 0)

    private val clashProxiesKey = Regex("""(?m)^\s*"?proxies"?\s*:""")

    private suspend fun parseRawInternal(
        text: String,
        fileName: String,
        depth: Int,
    ): List<AbstractBean>? {
        if (clashProxiesKey.containsMatchIn(text)) {
            // clash & meta
            parseClashYaml(text)?.takeIf { it.isNotEmpty() }?.let { return it }
        } else if (text.contains("[Interface]")) {
            // wireguard
            try {
                val beans = parseWireGuard(text).map {
                    if (fileName.isNotBlank()) it.name = fileName.removeSuffix(".conf")
                    it
                }.filterUsableProxies("wireguard")
                if (beans.isNotEmpty()) return beans
            } catch (e: Exception) {
                Logs.w(e)
            }
        }

        try {
            val json = JSONTokener(text).nextValue()
            parseJSON(json).takeIf { it.isNotEmpty() }?.let { return it }
        } catch (ignored: Exception) {
        }

        try {
            val decoded = text.decodeBase64UrlSafe()
            // A base64-wrapped YAML/JSON subscription gets one full retry.
            if (depth == 0 && (clashProxiesKey.containsMatchIn(decoded) ||
                    decoded.trimStart().startsWith("{") ||
                    decoded.trimStart().startsWith("["))
            ) {
                parseRawInternal(decoded, fileName, depth + 1)?.let { return it }
            }
            parseProxies(decoded).takeIf { it.isNotEmpty() }?.let { return it }
        } catch (e: Exception) {
            Logs.w(e)
        }

        try {
            return parseProxies(text).takeIf { it.isNotEmpty() }
        } catch (e: SubscriptionFoundException) {
            throw e
        } catch (ignored: Exception) {
        }

        return null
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
     * bad entries are skipped, never fatal to the whole subscription.
     */
    @Suppress("UNCHECKED_CAST")
    private fun parseClashYaml(text: String): List<AbstractBean>? {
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
            return null
        }

        val proxies = mutableListOf<AbstractBean>()
        var skipped = 0
        for (proxy in proxyList) {
            try {
                val bean = parseClashProxy(proxy)
                if (bean != null) {
                    proxies.add(bean)
                } else {
                    skipped++
                }
            } catch (e: Exception) {
                skipped++
                Logs.w("Skipped malformed Clash proxy ${proxy["name"]}: ${e.message}")
            }
        }
        if (skipped > 0) {
            Logs.w("Clash YAML: skipped $skipped of ${proxyList.size} proxies")
        }

        // Drop unusable entries before defaults are applied: defaults
        // (127.0.0.1, port 1080) would mask the missing fields.
        val usable = proxies.filterUsableProxies("clash yaml")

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
        return usable
    }

    /** Returns null for entries that must be skipped (unknown or unusable). */
    @Suppress("UNCHECKED_CAST")
    private fun parseClashProxy(proxy: Map<String, Any?>): AbstractBean? {
        // Note: YAML numbers parsed as "Long"
        return when (proxy["type"].yamlStr()) {
            "socks5" -> SOCKSBean().apply {
                serverAddress = proxy["server"].yamlStr() ?: return null
                serverPort = proxy["port"].yamlInt() ?: return null
                username = proxy["username"].yamlStr()
                password = proxy["password"].yamlStr()
                name = proxy["name"].yamlStr()
            }

            "http" -> HttpBean().apply {
                serverAddress = proxy["server"].yamlStr() ?: return null
                serverPort = proxy["port"].yamlInt() ?: return null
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
                    serverAddress = proxy["server"].yamlStr() ?: return null
                    serverPort = proxy["port"].yamlInt() ?: return null
                    password = proxy["password"].yamlStr()
                    method = clashCipher(proxy["cipher"].yamlStr() ?: return null)
                    plugin = ssPlugin.joinToString(";")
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

                    else -> return null
                }

                bean.serverAddress = proxy["server"].yamlStr() ?: return null
                bean.serverPort = proxy["port"].yamlInt() ?: return null

                // Transports/encryption the sing-box core cannot map:
                // skip explicitly instead of importing a dead node.
                val network = proxy["network"].yamlStr()
                if (network == "xhttp" || network == "splithttp") return null
                if (proxy["encryption"].yamlStr()?.contains("mlkem") == true) return null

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
                                }
                            }
                        }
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
            beans.add(peerBean.applyDefaultValues())
        }
        if (beans.isEmpty()) error("Empty available peer list")
        return beans
    }

    fun parseJSON(json: Any): List<AbstractBean> {
        val proxies = ArrayList<AbstractBean>()

        if (json is JSONObject) {
            when {
                json.has("server") && (json.has("up") || json.has("up_mbps")) -> {
                    return listOf(json.parseHysteria1Json()).filterUsableProxies("json")
                }

                json.has("method") -> {
                    return listOf(json.parseShadowsocks()).filterUsableProxies("json")
                }

                json.has("remote_addr") -> {
                    return listOf(json.parseTrojanGo()).filterUsableProxies("json")
                }

                json.has("outbounds") -> {
                    return json.getJSONArray("outbounds")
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
                }

                json.has("server") && json.has("server_port") -> {
                    return listOf(ConfigBean().applyDefaultValues().apply {
                        type = 1
                        config = json.toStringPretty()
                    }).filterUsableProxies("json")
                }
            }
        } else {
            json as JSONArray
            json.forEach { _, it ->
                if (isJsonObjectValid(it)) {
                    proxies.addAll(parseJSON(it))
                }
            }
        }

        proxies.forEach { it.initializeDefaultValues() }
        return proxies.filterUsableProxies("json")
    }

}

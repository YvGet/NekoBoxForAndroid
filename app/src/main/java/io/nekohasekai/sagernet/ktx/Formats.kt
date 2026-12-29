package io.nekohasekai.sagernet.ktx

import com.google.gson.JsonParser
import io.nekohasekai.sagernet.fmt.AbstractBean
import io.nekohasekai.sagernet.fmt.Serializable
import io.nekohasekai.sagernet.fmt.http.parseHttp
import io.nekohasekai.sagernet.fmt.hysteria.parseHysteria1
import io.nekohasekai.sagernet.fmt.hysteria.parseHysteria2
import io.nekohasekai.sagernet.fmt.parseUniversal
import io.nekohasekai.sagernet.fmt.shadowsocks.parseShadowsocks
import io.nekohasekai.sagernet.fmt.socks.parseSOCKS
import io.nekohasekai.sagernet.fmt.trojan.parseTrojan
import io.nekohasekai.sagernet.fmt.tuic.parseTuic
import io.nekohasekai.sagernet.fmt.v2ray.parseV2Ray
import moe.matsuri.nb4a.proxy.anytls.parseAnytls
import moe.matsuri.nb4a.utils.JavaUtil.gson
import moe.matsuri.nb4a.utils.Util
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// JSON & Base64

fun JSONObject.toStringPretty(): String {
    return gson.toJson(JsonParser.parseString(this.toString()))
}

inline fun <reified T : Any> JSONArray.filterIsInstance(): List<T> {
    val list = mutableListOf<T>()
    for (i in 0 until this.length()) {
        if (this[i] is T) list.add(this[i] as T)
    }
    return list
}

inline fun JSONArray.forEach(action: (Int, Any) -> Unit) {
    for (i in 0 until this.length()) {
        action(i, this[i])
    }
}

inline fun JSONObject.forEach(action: (String, Any) -> Unit) {
    for (k in this.keys()) {
        action(k, this.get(k))
    }
}

fun isJsonObjectValid(j: Any): Boolean {
    if (j is JSONObject) return true
    if (j is JSONArray) return true
    try {
        JSONObject(j as String)
    } catch (ex: JSONException) {
        try {
            JSONArray(j)
        } catch (ex1: JSONException) {
            return false
        }
    }
    return true
}

// wtf hutool
fun JSONObject.getStr(name: String): String? {
    val obj = this.opt(name) ?: return null
    if (obj is String) {
        if (obj.isBlank()) {
            return null
        }
        return obj
    } else {
        return null
    }
}

fun JSONObject.getBool(name: String): Boolean? {
    return try {
        getBoolean(name)
    } catch (ignored: Exception) {
        null
    }
}


// 重名了喵
fun JSONObject.getIntNya(name: String): Int? {
    return try {
        getInt(name)
    } catch (ignored: Exception) {
        null
    }
}


fun String.decodeBase64UrlSafe(): String {
    return String(Util.b64Decode(this))
}

// Sub

class SubscriptionFoundException(val link: String) : RuntimeException()

/**
 * Import-time sanity gate: a parsed node missing its server, a valid port,
 * or the credential its protocol cannot work without would only fail later
 * at connect time (a "phantom" node). Such nodes are skipped at import.
 * ConfigBean passthrough nodes are exempt: their fields live in raw JSON
 * and are validated by the core (tracked separately).
 *
 * Returns null when the node is usable, otherwise why it must be skipped.
 */
fun AbstractBean.unusableReason(): io.nekohasekai.sagernet.group.SkipReason? {
    val missing = io.nekohasekai.sagernet.group.SkipReason.MISSING_FIELD
    val invalid = io.nekohasekai.sagernet.group.SkipReason.INVALID_FIELD
    val credential = io.nekohasekai.sagernet.group.SkipReason.MISSING_CREDENTIAL
    if (this is moe.matsuri.nb4a.proxy.config.ConfigBean) return null
    // Plugin profiles are skipped at import with a counted report;
    // stored ones stay readable but cannot connect.
    val unsupportedPlugin = io.nekohasekai.sagernet.group.SkipReason.UNSUPPORTED_PLUGIN
    when (this) {
        is io.nekohasekai.sagernet.fmt.trojan_go.TrojanGoBean,
        is io.nekohasekai.sagernet.fmt.naive.NaiveBean,
        is io.nekohasekai.sagernet.fmt.mieru.MieruBean,
        is moe.matsuri.nb4a.proxy.neko.NekoBean -> return unsupportedPlugin
        is io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean ->
            if (protocol != null && protocol != io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean.PROTOCOL_UDP) {
                return unsupportedPlugin
            }
    }
    if (serverAddress.isNullOrBlank()) return missing
    fun portReason(): io.nekohasekai.sagernet.group.SkipReason? =
        if ((serverPort ?: 0) !in 1..65535) invalid else null

    return when (this) {
        is io.nekohasekai.sagernet.fmt.hysteria.HysteriaBean -> when {
            serverPorts.isNullOrBlank() -> missing
            protocolVersion == 2 && authPayload.isNullOrBlank() -> credential
            else -> null
        }

        is io.nekohasekai.sagernet.fmt.v2ray.VMessBean -> when {
            // Transports/encryption the sing-box core cannot map.
            type == "xhttp" || type == "splithttp" ->
                io.nekohasekai.sagernet.group.SkipReason.UNSUPPORTED_TRANSPORT

            isVLESS && encryption?.contains("mlkem") == true ->
                io.nekohasekai.sagernet.group.SkipReason.UNSUPPORTED_TRANSPORT

            portReason() != null -> portReason()
            uuid.isNullOrBlank() -> credential
            else -> null
        }

        is io.nekohasekai.sagernet.fmt.shadowsocks.ShadowsocksBean -> when {
            portReason() != null -> portReason()
            method.isNullOrBlank() -> missing
            password.isNullOrBlank() -> credential
            else -> null
        }

        is io.nekohasekai.sagernet.fmt.trojan.TrojanBean -> when {
            portReason() != null -> portReason()
            password.isNullOrBlank() -> credential
            else -> null
        }

        is io.nekohasekai.sagernet.fmt.tuic.TuicBean -> when {
            // TUIC v4 is rejected by the builder; never import it.
            protocolVersion == 4 ->
                io.nekohasekai.sagernet.group.SkipReason.UNSUPPORTED_VERSION

            portReason() != null -> portReason()
            uuid.isNullOrBlank() || token.isNullOrBlank() -> credential
            else -> null
        }

        is moe.matsuri.nb4a.proxy.anytls.AnyTLSBean -> when {
            portReason() != null -> portReason()
            password.isNullOrBlank() -> credential
            else -> null
        }

        is io.nekohasekai.sagernet.fmt.wireguard.WireGuardBean -> when {
            portReason() != null -> portReason()
            privateKey.isNullOrBlank() || peerPublicKey.isNullOrBlank() -> credential
            else -> null
        }

        else -> portReason()
    }
}

fun AbstractBean.isUsableProxy(): Boolean = unusableReason() == null

/**
 * Provider "notice" pseudo-nodes (upstream #1121): panels inject entries
 * named like "剩余流量：100GB" that are announcements, not servers.
 * Conservative phrase match on the display name only.
 */
private val TRAFFIC_NOTICE_PHRASES = listOf(
    "剩余流量", "已用流量", "总流量", "流量重置", "到期时间", "过期时间",
    "套餐到期", "官网地址", "请更新订阅", "订阅已过期",
    "Remaining Traffic", "Traffic Remaining", "Traffic Used",
)

fun AbstractBean.isTrafficNotice(): Boolean {
    val display = name?.trim().orEmpty()
    if (display.isEmpty()) return false
    return TRAFFIC_NOTICE_PHRASES.any { display.contains(it, ignoreCase = true) }
}

/** Splits parsed beans into usable ones and a per-entry skip report. */
fun List<AbstractBean>.splitUsableProxies(): Pair<List<AbstractBean>, List<io.nekohasekai.sagernet.group.SkippedProxy>> {
    val usable = mutableListOf<AbstractBean>()
    val skipped = mutableListOf<io.nekohasekai.sagernet.group.SkippedProxy>()
    forEachIndexed { index, bean ->
        val reason = if (bean.isTrafficNotice()) {
            io.nekohasekai.sagernet.group.SkipReason.TRAFFIC_NOTICE
        } else {
            bean.unusableReason()
        }
        if (reason == null) {
            usable.add(bean)
        } else {
            skipped.add(
                io.nekohasekai.sagernet.group.SkippedProxy(index + 1, bean.name, reason)
            )
        }
    }
    return usable to skipped
}

fun List<AbstractBean>.filterUsableProxies(source: String): List<AbstractBean> {
    val (usable, skipped) = splitUsableProxies()
    if (skipped.isNotEmpty()) {
        Logs.w("Skipped ${skipped.size} unusable proxies from $source")
    }
    return usable
}

suspend fun parseProxies(text: String): List<AbstractBean> =
    parseProxiesDetailed(text).proxies

suspend fun parseProxiesDetailed(
    text: String
): io.nekohasekai.sagernet.group.ParseResult {
    val links = text.split('\n').flatMap { it.trim().split(' ') }
    val linksByLine = text.split('\n').map { it.trim() }

    val entities = ArrayList<AbstractBean>()
    val entitiesByLine = ArrayList<AbstractBean>()
    val skipped = ArrayList<io.nekohasekai.sagernet.group.SkippedProxy>()
    val skippedByLine = ArrayList<io.nekohasekai.sagernet.group.SkippedProxy>()

    fun String.parseLink(
        entities: ArrayList<AbstractBean>,
        skipped: ArrayList<io.nekohasekai.sagernet.group.SkippedProxy>,
        index: Int,
    ) {
        if (startsWith("clash://install-config?") || startsWith("sn://subscription?")) {
            throw SubscriptionFoundException(this)
        }

        fun <T : AbstractBean> addParsed(parse: () -> T) {
            runCatching { parse() }
                .onSuccess { entities.add(it) }
                .onFailure {
                    Logs.w(it)
                    skipped.add(
                        io.nekohasekai.sagernet.group.SkippedProxy(
                            index + 1, null,
                            io.nekohasekai.sagernet.group.SkipReason.BROKEN_LINK
                        )
                    )
                }
        }

        if (startsWith("sn://")) {
            Logs.d("Try parse universal link")
            addParsed { parseUniversal(this) }
        } else if (startsWith("socks://") || startsWith("socks4://") || startsWith("socks4a://") || startsWith(
                "socks5://"
            )
        ) {
            Logs.d("Try parse socks link")
            addParsed { parseSOCKS(this) }
        } else if (matches("(http|https)://.*".toRegex())) {
            Logs.d("Try parse http link")
            runCatching {
                entities.add(parseHttp(this))
            }.onFailure {
                Logs.w(it)
                val clashUrl = HttpUrl.Builder()
                    .scheme("https")
                    .host("install-config")
                    .addQueryParameter("url", this)
                    .build()
                    .toString()
                    .replaceFirst("https://", "clash://")
                throw (SubscriptionFoundException(clashUrl))
            }
        } else if (startsWith("vmess://")) {
            Logs.d("Try parse v2ray link")
            addParsed { parseV2Ray(this) }
        } else if (startsWith("vless://")) {
            Logs.d("Try parse vless link")
            addParsed { parseV2Ray(this) }
        } else if (startsWith("trojan://")) {
            Logs.d("Try parse trojan link")
            addParsed { parseTrojan(this) }
        } else if (startsWith("trojan-go://") || startsWith("naive+")) {
            // Plugin links are recognized only to be skipped and counted;
            // credentials are not parsed.
            skipped.add(
                io.nekohasekai.sagernet.group.SkippedProxy(
                    index + 1, null,
                    io.nekohasekai.sagernet.group.SkipReason.UNSUPPORTED_PLUGIN
                )
            )
        } else if (startsWith("ss://")) {
            Logs.d("Try parse shadowsocks link")
            addParsed { parseShadowsocks(this) }
        } else if (startsWith("hysteria://")) {
            Logs.d("Try parse hysteria1 link")
            addParsed { parseHysteria1(this) }
        } else if (startsWith("hysteria2://") || startsWith("hy2://")) {
            Logs.d("Try parse hysteria2 link")
            addParsed { parseHysteria2(this) }
        } else if (startsWith("tuic://")) {
            Logs.d("Try parse TUIC link")
            addParsed { parseTuic(this) }
        } else if (startsWith("anytls://")) {
            Logs.d("Try parse anytls link")
            addParsed { parseAnytls(this) }
        } else if (contains("://")) {
            // Looks like a share link, but no parser recognizes the scheme.
            skipped.add(
                io.nekohasekai.sagernet.group.SkippedProxy(
                    index + 1, null,
                    io.nekohasekai.sagernet.group.SkipReason.UNKNOWN_PROTOCOL
                )
            )
        }
    }

    links.forEachIndexed { index, link -> link.parseLink(entities, skipped, index) }
    linksByLine.forEachIndexed { index, link ->
        link.parseLink(entitiesByLine, skippedByLine, index)
    }
//    var isBadLink = false
    if (entities.onEach { it.initializeDefaultValues() }.size == entitiesByLine.onEach { it.initializeDefaultValues() }.size) run test@{
        entities.forEachIndexed { index, bean ->
            val lineBean = entitiesByLine[index]
            if (bean == lineBean && bean.displayName() != lineBean.displayName()) {
//                isBadLink = true
                return@test
            }
        }
    }
    val useSplit = entities.size > entitiesByLine.size
    val parsed = if (useSplit) entities else entitiesByLine
    val linkSkips = if (useSplit) skipped else skippedByLine
    val (usable, unusableSkips) = parsed.splitUsableProxies()
    if (unusableSkips.isNotEmpty()) {
        Logs.w("Skipped ${unusableSkips.size} unusable proxies from link list")
    }
    return io.nekohasekai.sagernet.group.ParseResult(
        proxies = usable,
        skipped = linkSkips + unusableSkips,
    )
}

fun <T : Serializable> T.applyDefaultValues(): T {
    initializeDefaultValues()
    return this
}
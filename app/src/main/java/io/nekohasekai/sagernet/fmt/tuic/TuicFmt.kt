package io.nekohasekai.sagernet.fmt.tuic

import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ktx.linkBuilder
import io.nekohasekai.sagernet.ktx.toLink
import io.nekohasekai.sagernet.ktx.urlSafe
import moe.matsuri.nb4a.SingBoxOptions
import moe.matsuri.nb4a.utils.listByLineOrComma
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

fun parseTuic(url: String): TuicBean {
    // https://github.com/daeuniverse/dae/discussions/182
    val link = url.replace("tuic://", "https://").toHttpUrlOrNull() ?: error(
        "invalid tuic link $url"
    )
    return TuicBean().apply {
        protocolVersion = 5

        name = link.fragment
        serverAddress = link.host
        serverPort = link.port

        val rawUser = link.username
        val rawPass = link.password

        // TUIC has no official URI scheme; panels emit several userinfo
        // shapes: uuid:password@, uuid@ with password in the password
        // slot, and base64(uuid:password)@ (3x-ui family, upstream #1090).
        fun splitUserinfo(user: String, pass: String): Pair<String, String> {
            if (pass.isNotBlank()) return user to pass
            if (user.contains(":")) {
                val parts = user.split(":", limit = 2)
                return parts[0] to parts.getOrElse(1) { "" }
            }
            val decoded = runCatching {
                String(moe.matsuri.nb4a.utils.Util.b64Decode(user))
            }.getOrNull()
            if (decoded != null && decoded.contains(":")) {
                val parts = decoded.split(":", limit = 2)
                return parts[0] to parts.getOrElse(1) { "" }
            }
            return user to pass
        }

        val (parsedUuid, parsedToken) = splitUserinfo(rawUser, rawPass)
        uuid = parsedUuid
        token = parsedToken

        fun boolParam(vararg names: String): Boolean? {
            for (name in names) {
                link.queryParameter(name)?.let {
                    return it == "1" || it.equals("true", ignoreCase = true)
                }
            }
            return null
        }

        link.queryParameter("sni")?.let {
            sni = it
        }
        (link.queryParameter("congestion_control")
            ?: link.queryParameter("congestion-controller"))?.let {
            congestionController = it
        }
        (link.queryParameter("udp_relay_mode")
            ?: link.queryParameter("udp-relay-mode"))?.let {
            udpRelayMode = it
        }
        link.queryParameter("alpn")?.let {
            alpn = it
        }
        boolParam("allow_insecure", "allow-insecure", "insecure")?.let {
            allowInsecure = it
        }
        boolParam("disable_sni", "disable-sni")?.let {
            disableSNI = it
        }
        boolParam("reduce_rtt", "reduce-rtt")?.let {
            reduceRTT = it
        }
    }
}

fun TuicBean.toUri(): String {
    val builder = linkBuilder().username(uuid).password(token).host(serverAddress).port(serverPort)

    builder.addQueryParameter("congestion_control", congestionController)
    builder.addQueryParameter("udp_relay_mode", udpRelayMode)

    if (sni.isNotBlank()) builder.addQueryParameter("sni", sni)
    if (alpn.isNotBlank()) builder.addQueryParameter("alpn", alpn)
    if (allowInsecure) builder.addQueryParameter("allow_insecure", "1")
    if (disableSNI) builder.addQueryParameter("disable_sni", "1")
    if (name.isNotBlank()) builder.encodedFragment(name.urlSafe())

    return builder.toLink("tuic")
}

fun buildSingBoxOutboundTuicBean(bean: TuicBean): SingBoxOptions.Outbound_TUICOptions {
    if (bean.protocolVersion == 4) throw Exception("TUIC v4 is no longer supported")
    return SingBoxOptions.Outbound_TUICOptions().apply {
        type = "tuic"
        server = bean.serverAddress
        server_port = bean.serverPort
        uuid = bean.uuid
        password = bean.token
        congestion_control = bean.congestionController
        when (bean.udpRelayMode) {
            "quic" -> udp_relay_mode = "quic"
        }
        zero_rtt_handshake = bean.reduceRTT
        tls = SingBoxOptions.OutboundTLSOptions().apply {
            if (bean.sni.isNotBlank()) {
                server_name = bean.sni
            }
            if (bean.alpn.isNotBlank()) {
                alpn = bean.alpn.listByLineOrComma()
            }
            if (bean.caText.isNotBlank()) {
                certificate = bean.caText
            }
            disable_sni = bean.disableSNI
            insecure = bean.allowInsecure || DataStore.globalAllowInsecure
            enabled = true
        }
    }
}

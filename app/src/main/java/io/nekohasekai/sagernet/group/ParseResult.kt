package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.fmt.AbstractBean

/** Why a single entry was skipped during import. */
enum class SkipReason {
    /** A required field (server, port, cipher, ...) is absent. */
    MISSING_FIELD,

    /** A field is present but unusable (e.g. port out of range). */
    INVALID_FIELD,

    /** The protocol/type is not recognized by this client. */
    UNKNOWN_PROTOCOL,

    /** A share link could not be parsed. */
    BROKEN_LINK,

    /** The credential the protocol cannot work without is absent. */
    MISSING_CREDENTIAL,

    /** Transport/encryption the sing-box core cannot map (xhttp, mlkem). */
    UNSUPPORTED_TRANSPORT,

    /** Protocol version no longer supported (TUIC v4). */
    UNSUPPORTED_VERSION,

    /** The entry is structurally malformed. */
    MALFORMED_ENTRY,

    /** A traffic-notice placeholder inserted by the provider, not a node. */
    TRAFFIC_NOTICE,

    /** Plugin profile (Trojan-Go/Naive/Mieru/Hysteria1 non-UDP); plugin support was removed. */
    UNSUPPORTED_PLUGIN,
}

data class SkippedProxy(
    /** 1-based position in the source list, when known. */
    val index: Int?,
    /** Node name, when it could be read before the entry failed. */
    val name: String?,
    val reason: SkipReason,
)

/** Why a whole parse produced no usable proxies. */
enum class ParseFailure {
    EMPTY_CONTENT,
    UNRECOGNIZED_FORMAT,
    NO_USABLE_PROXIES,
    LEGACY_DNS_FORMAT,
}

/** Non-fatal observations about an otherwise successful parse. */
enum class ParseWarning {
    /** The config uses the pre-1.14 sing-box DNS format; nodes imported, DNS part ignored. */
    LEGACY_DNS_IGNORED,

    /** A node asked to dial through another node/group; the chain was not imported. */
    DIALER_PROXY_IGNORED,
}

data class ParseResult(
    val proxies: List<AbstractBean>,
    val skipped: List<SkippedProxy> = emptyList(),
    val failure: ParseFailure? = null,
    val warnings: List<ParseWarning> = emptyList(),
) {
    /** Entries seen in the source, usable or not. */
    val total: Int get() = proxies.size + skipped.size
}

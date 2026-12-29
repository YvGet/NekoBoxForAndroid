package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.ktx.SubscriptionFoundException
import io.nekohasekai.sagernet.ktx.app

/** User-facing category of a subscription update/import failure. */
enum class UpdateFailureKind {
    NETWORK,

    /** The system provides no default network interface to the core. */
    NETWORK_INTERFACE,
    HTTP_STATUS,
    CERTIFICATE,
    HTML_RESPONSE,
    EMPTY_CONTENT,
    UNRECOGNIZED_FORMAT,
    NO_USABLE_PROXIES,
    LEGACY_DNS_FORMAT,
    UNKNOWN,
}

data class UpdateFailure(
    val kind: UpdateFailureKind,
    val httpCode: Int? = null,
)

/** Thrown when a subscription body parses to no usable proxies. */
class SubscriptionParseException(val failure: ParseFailure) :
    Exception("subscription parse failed: $failure")

/** Thrown for update failures already classified at the throw site. */
class SubscriptionUpdateException(
    val kind: UpdateFailureKind,
    val httpCode: Int? = null,
) : Exception("subscription update failed: $kind")

private val httpStatusPattern = Regex("""\bHTTP[/ ]?(\d{3})\b""")

/**
 * Maps any update/import throwable to a user-facing category. Raw exception
 * text (Go dial errors, Kotlin cast errors, class names) belongs in logs,
 * never in front of the user.
 */
fun classifyUpdateFailure(e: Throwable): UpdateFailure {
    var current: Throwable? = e
    while (current != null) {
        when (current) {
            is SubscriptionUpdateException ->
                return UpdateFailure(current.kind, current.httpCode)

            is SubscriptionParseException -> return UpdateFailure(
                when (current.failure) {
                    ParseFailure.EMPTY_CONTENT -> UpdateFailureKind.EMPTY_CONTENT
                    ParseFailure.UNRECOGNIZED_FORMAT -> UpdateFailureKind.UNRECOGNIZED_FORMAT
                    ParseFailure.NO_USABLE_PROXIES -> UpdateFailureKind.NO_USABLE_PROXIES
                    ParseFailure.LEGACY_DNS_FORMAT -> UpdateFailureKind.LEGACY_DNS_FORMAT
                }
            )

            is SubscriptionFoundException ->
                return UpdateFailure(UpdateFailureKind.UNRECOGNIZED_FORMAT)
        }
        current = current.cause
    }

    val message = e.message ?: ""
    httpStatusPattern.find(message)?.let {
        return UpdateFailure(UpdateFailureKind.HTTP_STATUS, it.groupValues[1].toIntOrNull())
    }
    val lower = message.lowercase()
    return when {
        "missing default interface" in lower ||
            "software caused connection abort" in lower ||
            "no default interface" in lower ->
            UpdateFailure(UpdateFailureKind.NETWORK_INTERFACE)

        "x509" in lower || "certificate" in lower || "tls handshake" in lower ||
            "ssl" in lower ->
            UpdateFailure(UpdateFailureKind.CERTIFICATE)

        "dial" in lower || "timeout" in lower || "timed out" in lower ||
            "connection refused" in lower || "connection reset" in lower ||
            "no such host" in lower || "network is unreachable" in lower ||
            "i/o timeout" in lower || "eof" in lower ->
            UpdateFailure(UpdateFailureKind.NETWORK)

        else -> UpdateFailure(UpdateFailureKind.UNKNOWN)
    }
}

fun UpdateFailure.localizedMessage(): String = when (kind) {
    UpdateFailureKind.NETWORK -> app.getString(R.string.update_failed_network)
    UpdateFailureKind.NETWORK_INTERFACE -> app.getString(R.string.update_failed_network_interface)
    UpdateFailureKind.HTTP_STATUS ->
        app.getString(R.string.update_failed_http, httpCode ?: 0)

    UpdateFailureKind.CERTIFICATE -> app.getString(R.string.update_failed_certificate)
    UpdateFailureKind.HTML_RESPONSE -> app.getString(R.string.update_failed_html)
    UpdateFailureKind.EMPTY_CONTENT -> app.getString(R.string.update_failed_empty)
    UpdateFailureKind.UNRECOGNIZED_FORMAT -> app.getString(R.string.update_failed_unrecognized)
    UpdateFailureKind.NO_USABLE_PROXIES -> app.getString(R.string.update_failed_no_usable)
    UpdateFailureKind.LEGACY_DNS_FORMAT -> app.getString(R.string.update_failed_legacy_dns)
    UpdateFailureKind.UNKNOWN -> app.getString(R.string.update_failed_unknown)
}

fun SkipReason.localizedText(): String = app.getString(
    when (this) {
        SkipReason.MISSING_FIELD -> R.string.skip_reason_missing_field
        SkipReason.INVALID_FIELD -> R.string.skip_reason_invalid_field
        SkipReason.UNKNOWN_PROTOCOL -> R.string.skip_reason_unknown_protocol
        SkipReason.BROKEN_LINK -> R.string.skip_reason_broken_link
        SkipReason.MISSING_CREDENTIAL -> R.string.skip_reason_missing_credential
        SkipReason.UNSUPPORTED_TRANSPORT -> R.string.skip_reason_unsupported_transport
        SkipReason.UNSUPPORTED_VERSION -> R.string.skip_reason_unsupported_version
        SkipReason.MALFORMED_ENTRY -> R.string.skip_reason_malformed_entry
        SkipReason.TRAFFIC_NOTICE -> R.string.skip_reason_traffic_notice
        SkipReason.UNSUPPORTED_PLUGIN -> R.string.skip_reason_unsupported_plugin
    }
)

fun ParseWarning.localizedText(): String = app.getString(
    when (this) {
        ParseWarning.LEGACY_DNS_IGNORED -> R.string.warning_legacy_dns_ignored
        ParseWarning.DIALER_PROXY_IGNORED -> R.string.warning_dialer_proxy_ignored
    }
)

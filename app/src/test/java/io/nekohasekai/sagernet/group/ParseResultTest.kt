package io.nekohasekai.sagernet.group

import io.nekohasekai.sagernet.ktx.SubscriptionFoundException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** P1: structured parse results, skip reporting, and failure classification. */
class ParseResultTest {

    private fun fixture(name: String): String =
        File("src/test/resources/subscription/$name").readText()

    private fun detailed(name: String): ParseResult = runBlocking {
        RawUpdater.parseRawDetailed(fixture(name))
    }

    @Test
    fun mixedBadLinksReportSkipsWithReasons() {
        val result = detailed("links-mixed-bad.txt")
        assertEquals(setOf("SS-Link", "Trojan-Ok"), result.proxies.map { it.name }.toSet())
        val reasons = result.skipped.map { it.reason }
        // The garbage vmess link parses into a credential-less phantom and
        // is reported as MISSING_CREDENTIAL; the unknown scheme is reported
        // as UNKNOWN_PROTOCOL.
        assertTrue(SkipReason.MISSING_CREDENTIAL in reasons)
        assertTrue(SkipReason.UNKNOWN_PROTOCOL in reasons)
        assertEquals(result.proxies.size + result.skipped.size, result.total)
    }

    @Test
    fun clashMalformedEntriesReportSkips() {
        val missingType = detailed("clash-malformed-missing-type.yaml")
        assertTrue(missingType.proxies.isNotEmpty())
        assertTrue(missingType.skipped.isNotEmpty())
        assertTrue(
            missingType.skipped.all { it.index != null }
        )

        val textPort = detailed("clash-malformed-port-text.yaml")
        assertTrue(textPort.proxies.isNotEmpty())
        assertTrue(textPort.skipped.isNotEmpty())
    }

    @Test
    fun clashUnknownTypesReportUnknownProtocol() {
        val result = detailed("clash-all-unknown-types.yaml")
        assertTrue(result.proxies.isEmpty())
        assertEquals(ParseFailure.NO_USABLE_PROXIES, result.failure)
        assertTrue(result.skipped.isNotEmpty())
        assertTrue(result.skipped.all { it.reason == SkipReason.UNKNOWN_PROTOCOL })
    }

    @Test
    fun clashTuicV4ReportsUnsupportedVersion() {
        val result = detailed("clash-tuic-token.yaml")
        assertTrue(
            result.skipped.any { it.reason == SkipReason.UNSUPPORTED_VERSION }
        )
    }

    @Test
    fun trafficNoticeNodesAreSkippedWithReason() {
        val result = detailed("links-traffic-notice.txt")
        assertEquals(2, result.proxies.size)
        assertEquals(
            2, result.skipped.count { it.reason == SkipReason.TRAFFIC_NOTICE }
        )
    }

    @Test
    fun clashXhttpReportsUnsupportedTransport() {
        val result = detailed("clash-xhttp.yaml")
        assertTrue(
            result.skipped.any { it.reason == SkipReason.UNSUPPORTED_TRANSPORT }
        )
    }

    @Test
    fun emptyContentReportsEmptyFailure() {
        val result = detailed("empty.txt")
        assertTrue(result.proxies.isEmpty())
        assertEquals(ParseFailure.EMPTY_CONTENT, result.failure)
    }

    @Test
    fun unknownJsonReportsUnrecognizedFailure() {
        val result = detailed("json-unknown.json")
        assertTrue(result.proxies.isEmpty())
        assertEquals(ParseFailure.UNRECOGNIZED_FORMAT, result.failure)
    }

    @Test
    fun legacyDnsConfigImportsNodesWithWarning() {
        val result = detailed("singbox-legacy-dns.json")
        assertEquals(1, result.proxies.size)
        assertTrue(ParseWarning.LEGACY_DNS_IGNORED in result.warnings)
    }

    @Test
    fun legacyDnsOnlyConfigReportsLegacyDnsFailure() {
        val result = runBlocking {
            RawUpdater.parseRawDetailed(
                """{"dns":{"servers":[{"tag":"remote","address":"https://dns.google/dns-query"}]}}"""
            )
        }
        assertTrue(result.proxies.isEmpty())
        assertEquals(ParseFailure.LEGACY_DNS_FORMAT, result.failure)
    }

    @Test
    fun classifierMapsHttpStatus() {
        val failure = classifyUpdateFailure(
            RuntimeException("HTTP 403 Forbidden: <!DOCTYPE html>")
        )
        assertEquals(UpdateFailureKind.HTTP_STATUS, failure.kind)
        assertEquals(403, failure.httpCode)
    }

    @Test
    fun classifierMapsNetworkAndCertificate() {
        assertEquals(
            UpdateFailureKind.NETWORK,
            classifyUpdateFailure(RuntimeException("dial tcp: i/o timeout")).kind
        )
        assertEquals(
            UpdateFailureKind.CERTIFICATE,
            classifyUpdateFailure(RuntimeException("x509: certificate expired")).kind
        )
    }

    @Test
    fun classifierMapsParseFailures() {
        assertEquals(
            UpdateFailureKind.NO_USABLE_PROXIES,
            classifyUpdateFailure(
                SubscriptionParseException(ParseFailure.NO_USABLE_PROXIES)
            ).kind
        )
        assertEquals(
            UpdateFailureKind.HTML_RESPONSE,
            classifyUpdateFailure(
                SubscriptionUpdateException(UpdateFailureKind.HTML_RESPONSE)
            ).kind
        )
        // The class-name leak from upstream #1201 must never reach the user.
        assertEquals(
            UpdateFailureKind.UNRECOGNIZED_FORMAT,
            classifyUpdateFailure(SubscriptionFoundException("https://example.com/sub")).kind
        )
    }

    @Test
    fun classifierMapsMissingDefaultInterface() {
        // Real-device failure 2026-12-21: core logs "missing default
        // interface" and dials abort; the user must see the interface hint,
        // not the raw dial error.
        assertEquals(
            UpdateFailureKind.NETWORK_INTERFACE,
            classifyUpdateFailure(
                RuntimeException(
                    "lookup gearclaw.top: dial tcp 223.5.5.5:443: connect: " +
                        "software caused connection abort"
                )
            ).kind
        )
        assertEquals(
            UpdateFailureKind.NETWORK_INTERFACE,
            classifyUpdateFailure(RuntimeException("network: missing default interface")).kind
        )
    }

    @Test
    fun classifierFallsBackToUnknown() {
        assertEquals(
            UpdateFailureKind.UNKNOWN,
            classifyUpdateFailure(RuntimeException("something entirely different")).kind
        )
    }
}

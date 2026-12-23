package moe.matsuri.nb4a.utils

/**
 * Redacts credentials from log text before it leaves the device.
 *
 * Defense in depth: call sites must not log secrets in release builds in the
 * first place; this scrubber is the second line for anything that still ends
 * up in logcat or neko.log (older versions, native core logs, exceptions).
 */
object LogRedactor {

    private const val MASK = "***"

    // Sensitive key names, including camelCase compounds such as
    // localProxyPassword: the sensitive word may sit inside a longer
    // identifier, so no word boundary is required before it. Requiring
    // \bpassword is exactly how the Settings dump leaked.
    private const val SENSITIVE_KEY =
        "[A-Za-z0-9_-]*(?:password|passwd|pwd|uuid|token|secret|private[_-]?key|" +
            "pre[_-]?shared[_-]?key|psk|auth[_-]?key|access[_-]?key|api[_-]?key|username)[A-Za-z0-9_-]*"

    // "password": "value" / 'localProxyPassword': 'value' (quoted fields)
    private val quotedField = Regex(
        """(?i)(["']?$SENSITIVE_KEY["']?\s*[:=]\s*)("[^"]*"|'[^']*')""",
    )

    // password=value / localProxyPassword: value (key: value dump form)
    private val bareField = Regex(
        """(?i)($SENSITIVE_KEY)(\s*[:=]\s*)[^\s,;}\]"']+""",
    )

    // scheme://userinfo@host -> scheme://***@host (share links, subscription URLs)
    private val uriUserinfo = Regex("""(?i)\b([a-z][a-z0-9+.-]*://)[^/\s@]+@""")

    // ?token=...&password=... in URLs
    private val querySecret = Regex(
        """(?i)([?&](?:token|password|passwd|pwd|secret|key|auth|uuid)=)[^&\s"']+""",
    )

    // Standalone UUIDs (node credentials even without a field name)
    private val uuid = Regex(
        """(?i)\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b""",
    )

    fun redact(text: String): String {
        var result = quotedField.replace(text) { m ->
            // Keep the field name and separator, mask the quoted value.
            val prefix = m.value.substringBefore('"', "").ifEmpty {
                m.value.substringBefore('\'', "")
            }
            // prefix above drops the opening quote; rebuild from group 1 when present.
            val head = m.groupValues[1]
            if (head.isNotEmpty()) "$head\"$MASK\"" else prefix + MASK
        }
        result = bareField.replace(result) { m -> "${m.groupValues[1]}${m.groupValues[2]}$MASK" }
        result = uriUserinfo.replace(result) { m -> "${m.groupValues[1]}$MASK@" }
        result = querySecret.replace(result) { m -> "${m.groupValues[1]}$MASK" }
        result = uuid.replace(result, MASK)
        return result
    }
}

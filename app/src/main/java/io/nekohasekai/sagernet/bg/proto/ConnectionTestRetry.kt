package io.nekohasekai.sagernet.bg.proto

/**
 * Recovery sequence used by the in-app connection test.
 *
 * A timeout of the HTTP request context does not mean that the outbound dial
 * has failed: the hysteria2 (QUIC) client keeps its shared handshake alive
 * after the caller's context expires (the client's own handshake timeout is
 * longer), so a retry can join that in-flight dial. Resetting first cancels
 * the handshake and starts it over. Therefore:
 *
 * 1. try once;
 * 2. on a timeout, retry without resetting so the retry can reuse the
 *    in-flight dial;
 * 3. only if that also fails, reset the outbound connections and try again.
 */
internal object ConnectionTestRetry {

    fun isTimeout(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("timeout") || lower.contains("deadline")
    }

    fun run(
        attempt: () -> Int,
        reset: () -> Unit,
        describe: (Exception) -> String,
        log: (String) -> Unit,
    ): Int {
        try {
            return attempt()
        } catch (e: Exception) {
            if (!isTimeout(describe(e))) throw e
        }
        log("connection test timeout, retry without reset to reuse the in-flight dial")
        try {
            return attempt()
        } catch (e: Exception) {
            log("connection test still failed (${describe(e)}), reset outbound connections and retry")
        }
        reset()
        return attempt()
    }
}

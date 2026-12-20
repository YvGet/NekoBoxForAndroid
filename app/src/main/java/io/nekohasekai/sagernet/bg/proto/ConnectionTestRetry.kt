package io.nekohasekai.sagernet.bg.proto

/**
 * Recovery sequence used by the in-app connection test.
 *
 * A timeout of the HTTP request context does not cancel the hysteria2 (QUIC)
 * handshake: the client keeps its shared pending dial alive until its own
 * handshake timeout. Waiting on that dial did not help in the field: the
 * v1.7.7 log shows both the initial attempt and the no-reset retry timing out,
 * then a fresh connection succeeding about 1.5 s after the reset. So every
 * retry now starts with reset outbound connections: after the first timeout,
 * reset and try again, up to three fresh attempts in total (5 s each).
 *
 * A QUIC session can also die with `received a stateless reset` (the peer has
 * forgotten the connection). That is retried the same way.
 *
 * The box captured before the test can be replaced while the test is running
 * (the user switched nodes). A late timeout must then neither reset nor test
 * the new box, so every retry first asks [isCurrent]; a stale box throws the
 * retryable error and lets the caller discard the result.
 */
internal object ConnectionTestRetry {

    const val MAX_ATTEMPTS = 3

    fun isRetryable(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("timeout") || lower.contains("deadline") ||
            lower.contains("stateless reset")
    }

    fun run(
        attempt: () -> Int,
        reset: () -> Unit,
        describe: (Exception) -> String,
        log: (String) -> Unit,
        isCurrent: () -> Boolean = { true },
    ): Int {
        var lastError: Exception
        try {
            return attempt()
        } catch (e: Exception) {
            if (!isRetryable(describe(e))) throw e
            lastError = e
        }
        for (retry in 1 until MAX_ATTEMPTS) {
            if (!isCurrent()) throw lastError
            log("connection test failed (${describe(lastError)}), reset outbound connections and retry ($retry/${MAX_ATTEMPTS - 1})")
            reset()
            try {
                return attempt()
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError
    }
}

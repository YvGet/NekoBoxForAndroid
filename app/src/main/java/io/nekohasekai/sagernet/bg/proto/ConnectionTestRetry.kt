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
 */
internal object ConnectionTestRetry {

    const val MAX_ATTEMPTS = 3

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
        var lastError: Exception? = null
        for (retry in 1 until MAX_ATTEMPTS) {
            if (lastError == null) {
                log("connection test timeout, reset outbound connections and retry ($retry/${MAX_ATTEMPTS - 1})")
            } else {
                log("connection test still failed (${describe(lastError)}), reset outbound connections and retry ($retry/${MAX_ATTEMPTS - 1})")
            }
            reset()
            try {
                return attempt()
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("connection test retry did not run")
    }
}

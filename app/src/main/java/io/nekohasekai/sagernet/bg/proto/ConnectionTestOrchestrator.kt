package io.nekohasekai.sagernet.bg.proto

/**
 * One user-visible connection test.
 *
 * A Hysteria2 client shares an in-progress handshake with every caller. The
 * old test waited on that shared handshake and then reset the whole box on
 * timeout, which hid the timeout in retries and killed unrelated connections.
 *
 * This orchestrator keeps the user's action, and only that action, in charge:
 * first discard a pre-existing pending handshake (established connections are
 * untouched), then make exactly one bounded attempt. There is no retry and no
 * box-wide reset on failure; failure is returned to the UI with its total time.
 */
internal class ConnectionTestOrchestrator(
    private val discardPendingHandshake: () -> Boolean,
    private val attempt: () -> Int,
    private val log: (String) -> Unit,
    private val elapsedRealtime: () -> Long,
) {

    fun run(): Int {
        val startedAt = elapsedRealtime()
        val discardedPending = discardPendingHandshake()
        try {
            val latency = attempt()
            log(
                "connection test succeeded: totalMs=${elapsedRealtime() - startedAt}, " +
                    "resultMs=$latency, discardedPendingHandshake=$discardedPending"
            )
            return latency
        } catch (e: Exception) {
            log(
                "connection test failed after ${elapsedRealtime() - startedAt}ms, " +
                    "discardedPendingHandshake=$discardedPending: ${e.message}"
            )
            throw e
        }
    }
}

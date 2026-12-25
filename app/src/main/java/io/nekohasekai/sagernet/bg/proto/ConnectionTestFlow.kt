package io.nekohasekai.sagernet.bg.proto

/**
 * Result of one user-visible connection test, as seen by the status bar.
 */
internal sealed interface ConnectionTestOutcome {
    /** The test succeeded; [elapsedMs] is the total time since the user tapped. */
    data class Available(val elapsedMs: Long, val retried: Boolean) : ConnectionTestOutcome

    /**
     * The box changed while the test ran (node switch or stop). The result
     * belongs to the old box and must not overwrite the current status text.
     */
    data object Stale : ConnectionTestOutcome

    /** The service is no longer connected; the UI should re-render the current state. */
    data object Disconnected : ConnectionTestOutcome

    /** The test failed for a reason worth showing to the user. */
    data class Failed(val error: Exception, val retried: Boolean) : ConnectionTestOutcome
}

/**
 * UI-side policy for one connection test tap, extracted from the status bar so
 * the event sequence can be verified without Android.
 *
 * One tap makes one [ConnectionTestOrchestrator] attempt. The only retry in the
 * app lives here: when the first attempt fails because it timed out (the
 * friendly message the core maps timeouts to), the user is told and one more
 * bounded attempt is made. Nothing else is retried, and a test that was
 * overtaken by a node switch or a stop is never shown.
 */
internal class ConnectionTestFlow(
    private val currentGeneration: () -> Int,
    private val isConnected: () -> Boolean,
    private val isTimeout: (Exception) -> Boolean,
    private val attempt: () -> Int,
    private val elapsedRealtime: () -> Long,
    private val log: (String) -> Unit,
    private val onRetry: () -> Unit = {},
) {

    fun run(generation: Int): ConnectionTestOutcome {
        val startedAt = elapsedRealtime()
        val firstError = try {
            attempt()
            null
        } catch (e: Exception) {
            e
        }
        if (firstError == null) {
            return settle(generation, ConnectionTestOutcome.Available(elapsedRealtime() - startedAt, retried = false))
        }
        if (generation != currentGeneration()) return ConnectionTestOutcome.Stale
        if (!isConnected()) return ConnectionTestOutcome.Disconnected
        if (!isTimeout(firstError)) return ConnectionTestOutcome.Failed(firstError, retried = false)

        log("connection test timed out; retrying once")
        onRetry()
        val retryError = try {
            attempt()
            null
        } catch (e: Exception) {
            e
        }
        return if (retryError == null) {
            settle(generation, ConnectionTestOutcome.Available(elapsedRealtime() - startedAt, retried = true))
        } else {
            settle(generation, ConnectionTestOutcome.Failed(retryError, retried = true))
        }
    }

    private fun settle(generation: Int, outcome: ConnectionTestOutcome): ConnectionTestOutcome = when {
        generation != currentGeneration() -> ConnectionTestOutcome.Stale
        !isConnected() -> ConnectionTestOutcome.Disconnected
        else -> outcome
    }
}

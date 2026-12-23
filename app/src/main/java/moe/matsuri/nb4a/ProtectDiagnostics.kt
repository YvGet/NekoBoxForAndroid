package moe.matsuri.nb4a

import java.util.concurrent.atomic.AtomicLong

/**
 * Pure, testable logic for the VpnService.protect path.
 *
 * protect() is the only thing keeping the core's own sockets out of the
 * VPN tunnel; if it silently no-ops, every direct dial (including the
 * DNS lookup of node domains) times out with no log explaining why.
 * These helpers make failures throw and stay visible in logs.
 */
object ProtectDiagnostics {

    enum class Outcome { OK, FAILED, NO_SERVICE }

    private val okCount = AtomicLong(0)
    private val failCount = AtomicLong(0)
    private val noServiceCount = AtomicLong(0)

    @Volatile
    private var lastOutcome: Outcome? = null

    /**
     * Record one protect attempt. Returns a log line when the outcome
     * changes (including the first attempt) so logs show the state
     * without one line per socket; null when nothing changed.
     */
    @Synchronized
    fun record(outcome: Outcome): String? {
        val count = when (outcome) {
            Outcome.OK -> okCount.incrementAndGet()
            Outcome.FAILED -> failCount.incrementAndGet()
            Outcome.NO_SERVICE -> noServiceCount.incrementAndGet()
        }
        if (outcome == lastOutcome) return null
        lastOutcome = outcome
        return "protect outcome=$outcome count=$count " +
            "(ok=${okCount.get()} failed=${failCount.get()} noService=${noServiceCount.get()})"
    }

    fun counts(): Triple<Long, Long, Long> =
        Triple(okCount.get(), failCount.get(), noServiceCount.get())

    /** Evaluate a protect attempt; throws instead of swallowing. */
    fun evaluate(hasService: Boolean, protectResult: Boolean?): Outcome = when {
        !hasService -> throw IllegalStateException(
            "protect failed: no VpnService instance (stale reference cleared?)"
        )
        protectResult != true -> throw IllegalStateException(
            "protect(fd) returned $protectResult"
        )
        else -> Outcome.OK
    }

    /** Identity-checked clear: only the current holder may clear itself. */
    fun <T> clearIfSame(current: T?, self: T): T? = if (current === self) null else current
}

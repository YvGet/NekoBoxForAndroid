package io.nekohasekai.sagernet

import go.Seq
import io.nekohasekai.sagernet.ktx.Logs
import java.lang.reflect.Field

/**
 * Guardian for the Seq ref 43 "Unknown reference" crash.
 *
 * Device evidence (2026-12-24, PR #26 preview): the permanent pin
 * raised the tracker baseline to 2 and the entry was still deleted,
 * so the net extra dec count is at least 2 and accumulates with
 * callbacks (crash stacks in FindConnectionOwner /
 * AutoDetectInterfaceControl / WIFIState), not a single finalizer
 * dec. A one-count pin therefore cannot hold.
 *
 * Construction: a high buffer baseline plus active replenishment.
 * SagerNet raises each process-lifetime interface to
 * [TARGET_BASELINE] before initCore (initCore's own pass inc lands
 * on the target). This guardian then polls every [POLL_INTERVAL_MS]
 * and immediately tops the count back up to the target whenever it
 * drops below, recording cumulative replenished count, first
 * replenishment time and rate. The replenished total is exactly
 * the net extra dec total, so it can be reconciled against the
 * Go-side per-method callback counters (SeqWatch callback lines)
 * to identify which callback path leaks decs.
 *
 * Accounting bound (unit-tested in refpin Ledger terms): the entry
 * is deleted only if more than TARGET_BASELINE-1 net decs land
 * inside a single poll interval before replenishment. At 5 ms
 * polling that is a burst of over 1023 net decs in 5 ms; sustained
 * leak rates up to roughly 200k net dec/s are absorbed by
 * replenishment. A sample taken mid-callback reads high by the
 * in-flight inc count and under-replenishes by that much; the next
 * poll catches the remainder, so the floor still holds.
 *
 * If the entry is already missing the guardian cannot resurrect
 * the refnum the Go proxies hold; it logs MISSING once. That
 * outcome means the burst bound above was exceeded.
 */
object SeqRefWatcher {

    private const val POLL_INTERVAL_MS = 5L

    /**
     * Tracker baseline floor for process-lifetime interfaces.
     * SagerNet pre-raises to TARGET_BASELINE-1, initCore's pass inc
     * reaches the target, guardian holds the floor thereafter.
     */
    const val TARGET_BASELINE = 1024

    @Volatile
    private var started = false

    /**
     * Pure guardian decision logic, unit-tested separately from the
     * polling thread. Feed refcnt samples (null = tracker entry
     * missing) with a millisecond clock; returns how many counts to
     * replenish and an optional log event.
     */
    class GuardianState(
        private val refnum: Int,
        private val target: Int = TARGET_BASELINE,
    ) {
        var replenishedTotal: Long = 0
            private set
        private var firstReplenishMs: Long = -1
        private var missingReported = false
        private var initialReported = false

        data class Decision(val replenish: Int, val event: String?)

        fun observe(sample: Int?, nowMs: Long): Decision {
            if (sample == null) {
                if (missingReported) return Decision(0, null)
                missingReported = true
                return Decision(
                    0,
                    "SeqGuardian: ref=$refnum tracker entry MISSING " +
                        "(burst bound exceeded) replenishedTotal=$replenishedTotal"
                )
            }
            if (!initialReported) {
                initialReported = true
                if (sample >= target) {
                    return Decision(0, "SeqGuardian: ref=$refnum initial refcnt=$sample target=$target")
                }
            }
            if (sample >= target) return Decision(0, null)
            val deficit = target - sample
            if (firstReplenishMs < 0) firstReplenishMs = nowMs
            replenishedTotal += deficit
            val elapsedSec = (nowMs - firstReplenishMs) / 1000.0
            val rate = if (elapsedSec > 0) replenishedTotal / elapsedSec else 0.0
            // Log the first replenishment, then each time the total
            // crosses a multiple of 100, so the log carries the
            // cumulative net-dec curve without flooding.
            val prevTotal = replenishedTotal - deficit
            val event = if (prevTotal == 0L || replenishedTotal / 100 > prevTotal / 100) {
                "SeqGuardian: ref=$refnum replenished +$deficit " +
                    "total=$replenishedTotal rate=${"%.1f".format(rate)}/s " +
                    "firstAtMs=$firstReplenishMs sampleWas=$sample"
            } else null
            return Decision(deficit, event)
        }
    }

    fun start(interfaces: List<Any>, refnums: List<Int>) {
        if (started) return
        started = true
        val refcntField = try {
            Seq.Ref::class.java.getDeclaredField("refcnt").apply { isAccessible = true }
        } catch (e: Throwable) {
            Logs.w("SeqGuardian: refcnt field unavailable, guardian disabled: $e")
            return
        }
        Logs.d(
            "SeqGuardian: guarding refnums=$refnums target=$TARGET_BASELINE " +
                "poll=${POLL_INTERVAL_MS}ms"
        )
        Thread({
            val states = refnums.map { it to GuardianState(it) }
            while (true) {
                val nowMs = System.currentTimeMillis()
                for ((index, pair) in states.withIndex()) {
                    val (refnum, state) = pair
                    val decision = state.observe(readRefcnt(refnum, refcntField), nowMs)
                    if (decision.replenish > 0) {
                        repeat(decision.replenish) { Seq.incRef(interfaces[index]) }
                    }
                    if (decision.event != null) Logs.d(decision.event)
                }
                try {
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "SeqRefGuardian").apply {
            isDaemon = true
            // Above-normal priority: replenishment latency is the
            // residual-gap term in the accounting bound.
            priority = Thread.MAX_PRIORITY - 1
            start()
        }
    }

    private fun readRefcnt(refnum: Int, refcntField: Field): Int? {
        val ref = try {
            Seq.getRef(refnum)
        } catch (_: RuntimeException) {
            return null // entry deleted from the tracker
        }
        // A reflection failure here must not masquerade as a missing
        // entry; let it kill the guardian thread visibly instead.
        return refcntField.getInt(ref)
    }
}

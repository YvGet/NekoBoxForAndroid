package io.nekohasekai.sagernet

import go.Seq
import io.nekohasekai.sagernet.ktx.Logs
import java.lang.reflect.Field

/**
 * Diagnostic watcher for the Seq ref 43 "Unknown reference" crash.
 *
 * Polls the Java Seq tracker refcnt of the three process-lifetime
 * interfaces (expected refnums 42/43/44) and logs only the first
 * observation, stable baseline changes, and anomalies (entry removed,
 * count below the pinned baseline of 2). Individual callback inc/dec
 * pairs are transient and balanced; a change must be seen in two
 * consecutive samples before it is logged, so a poll that happens to
 * land inside a callback does not produce noise.
 *
 * Evidence it provides in one device run, combined with the Go-side
 * SeqWatch cleanup log:
 * - baseline 2 -> 1 plus a SeqWatch cleanup line for the same ref:
 *   the pinned Go proxy allocation was finalized despite the pin;
 * - baseline 2 -> 1 with no cleanup line: the extra dec came from
 *   somewhere else (a second proxy for the same refnum, or another
 *   dec path), not from the InitCore proxy's finalizer;
 * - baseline stays 2 and no crash: the extra dec did not recur in
 *   this run (timing-dependent; not proof it cannot).
 *
 * It cannot attribute a dec to a caller: Seq.decRef is package
 * private inside the generated gomobile code and every dec path
 * (finalizer and callback return) funnels through it. Attribution
 * comes from correlating the baseline change with the Go cleanup
 * log, not from this watcher alone.
 */
object SeqRefWatcher {

    private const val POLL_INTERVAL_MS = 200L

    /** Baseline expected after pin inc + initCore pass inc. */
    const val PINNED_BASELINE = 2

    @Volatile
    private var started = false

    /**
     * Pure baseline-change detector, unit-tested separately from the
     * polling thread. Feed refcnt samples (null = tracker entry
     * missing); returns a log event string or null.
     */
    class BaselineTracker(private val refnum: Int) {
        private var baseline: Int? = null
        private var pending: Int? = null
        private var missingReported = false

        fun observe(sample: Int?): String? {
            if (sample == null) {
                if (missingReported) return null
                missingReported = true
                return "SeqWatch: ref=$refnum tracker entry MISSING " +
                    "(deleted; next callback would abort) lastBaseline=$baseline"
            }
            if (missingReported) {
                missingReported = false
                baseline = sample
                pending = null
                return "SeqWatch: ref=$refnum tracker entry reappeared refcnt=$sample"
            }
            val current = baseline
            if (current == null) {
                baseline = sample
                return "SeqWatch: ref=$refnum initial refcnt=$sample"
            }
            if (sample == current) {
                pending = null
                return null
            }
            if (pending != sample) {
                // First sighting of a different value; require a
                // confirming sample so transient callback inc/dec
                // pairs are not logged.
                pending = sample
                return null
            }
            baseline = sample
            pending = null
            val anomaly = if (sample < PINNED_BASELINE) " ANOMALY below pinned baseline" else ""
            return "SeqWatch: ref=$refnum refcnt baseline $current -> $sample$anomaly"
        }
    }

    fun start(refnums: List<Int>) {
        if (started) return
        started = true
        val refcntField = try {
            Seq.Ref::class.java.getDeclaredField("refcnt").apply { isAccessible = true }
        } catch (e: Throwable) {
            Logs.w("SeqWatch: refcnt field unavailable, watcher disabled: $e")
            return
        }
        Logs.d("SeqWatch: watching refnums=$refnums poll=${POLL_INTERVAL_MS}ms")
        Thread({
            val trackers = refnums.map { it to BaselineTracker(it) }
            while (true) {
                for ((refnum, tracker) in trackers) {
                    val event = tracker.observe(readRefcnt(refnum, refcntField))
                    if (event != null) Logs.d(event)
                }
                try {
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "SeqRefWatcher").apply {
            isDaemon = true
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
        // entry; let it kill the watcher thread visibly instead.
        return refcntField.getInt(ref)
    }
}

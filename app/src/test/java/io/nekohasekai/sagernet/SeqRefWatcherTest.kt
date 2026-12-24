package io.nekohasekai.sagernet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeqRefWatcherTest {

    @Test
    fun initialAndSteadyBaseline() {
        val tracker = SeqRefWatcher.BaselineTracker(43)
        assertEquals("SeqWatch: ref=43 initial refcnt=2", tracker.observe(2))
        repeat(100) { assertNull(tracker.observe(2)) }
    }

    @Test
    fun transientCallbackPairIsNotLogged() {
        val tracker = SeqRefWatcher.BaselineTracker(43)
        tracker.observe(2)
        // Poll lands inside a callback: inc seen, then back to baseline.
        assertNull(tracker.observe(3))
        assertNull(tracker.observe(2))
        assertNull(tracker.observe(2))
    }

    @Test
    fun stableDropBelowPinnedBaselineIsAnomaly() {
        val tracker = SeqRefWatcher.BaselineTracker(43)
        tracker.observe(2)
        assertNull(tracker.observe(1)) // first sighting, needs confirmation
        val event = tracker.observe(1)
        assertTrue(event!!.contains("refcnt baseline 2 -> 1"))
        assertTrue(event.contains("ANOMALY"))
        assertNull(tracker.observe(1))
    }

    @Test
    fun resolverRepassBaselineMovesAreLoggedOnce() {
        val tracker = SeqRefWatcher.BaselineTracker(44)
        tracker.observe(2)
        assertNull(tracker.observe(3))
        val up = tracker.observe(3)
        assertTrue(up!!.contains("refcnt baseline 2 -> 3"))
        assertTrue(!up.contains("ANOMALY"))
        assertNull(tracker.observe(2))
        assertTrue(tracker.observe(2)!!.contains("refcnt baseline 3 -> 2"))
    }

    @Test
    fun missingEntryReportedOnceAndReappearanceLogged() {
        val tracker = SeqRefWatcher.BaselineTracker(43)
        tracker.observe(2)
        val missing = tracker.observe(null)
        assertTrue(missing!!.contains("MISSING"))
        assertNull(tracker.observe(null))
        assertTrue(tracker.observe(2)!!.contains("reappeared"))
    }
}

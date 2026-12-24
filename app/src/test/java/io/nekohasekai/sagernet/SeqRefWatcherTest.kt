package io.nekohasekai.sagernet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeqRefWatcherTest {

    @Test
    fun steadyAtTargetNoReplenish() {
        val state = SeqRefWatcher.GuardianState(43)
        val first = state.observe(1024, 0)
        assertEquals(0, first.replenish)
        assertTrue(first.event!!.contains("initial refcnt=1024"))
        repeat(100) { assertEquals(0, state.observe(1024, it * 5L).replenish) }
        assertEquals(0L, state.replenishedTotal)
    }

    @Test
    fun dropReplenishedImmediatelySingleSample() {
        val state = SeqRefWatcher.GuardianState(43)
        state.observe(1024, 0)
        val d = state.observe(1020, 5)
        assertEquals(4, d.replenish)
        assertEquals(4L, state.replenishedTotal)
        assertTrue(d.event!!.contains("replenished +4 total=4"))
    }

    @Test
    fun aboveTargetNotTouched() {
        // Resolver repass / in-flight callback inc reads above target.
        val state = SeqRefWatcher.GuardianState(44)
        state.observe(1025, 0)
        assertEquals(0, state.observe(1030, 5).replenish)
        assertEquals(0L, state.replenishedTotal)
    }

    @Test
    fun cumulativeTotalEqualsNetDecAndLogsPerHundred() {
        val state = SeqRefWatcher.GuardianState(43)
        state.observe(1024, 0)
        var events = 0
        // 250 net decs over 250 polls (1 per 5ms = 200/s leak).
        for (i in 1..250) {
            val d = state.observe(1023, i * 5L)
            assertEquals(1, d.replenish)
            if (d.event != null) events++
        }
        assertEquals(250L, state.replenishedTotal)
        // First replenishment + crossings of 100 and 200.
        assertEquals(3, events)
    }

    @Test
    fun missingEntryReportedOnce() {
        val state = SeqRefWatcher.GuardianState(43)
        state.observe(1024, 0)
        val missing = state.observe(null, 5)
        assertEquals(0, missing.replenish)
        assertTrue(missing.event!!.contains("MISSING"))
        assertNull(state.observe(null, 10).event)
    }
}

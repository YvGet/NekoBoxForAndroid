package moe.matsuri.nb4a

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectDiagnosticsTest {

    @Test
    fun clearIfSame_onlyHolderClears() {
        val old = Any()
        val new = Any()
        // Old instance destroying late must not clear the new reference.
        assertTrue(ProtectDiagnostics.clearIfSame(new, old) === new)
        assertNull(ProtectDiagnostics.clearIfSame(new, new))
        assertNull(ProtectDiagnostics.clearIfSame<Any>(null, old))
    }

    @Test
    fun evaluate_throwsInsteadOfSwallowing() {
        assertThrows(IllegalStateException::class.java) {
            ProtectDiagnostics.evaluate(hasService = false, protectResult = null)
        }
        assertThrows(IllegalStateException::class.java) {
            ProtectDiagnostics.evaluate(hasService = true, protectResult = false)
        }
        assertEquals(
            ProtectDiagnostics.Outcome.OK,
            ProtectDiagnostics.evaluate(hasService = true, protectResult = true)
        )
    }

    @Test
    fun record_logsOnlyOnOutcomeChange() {
        // First record after a different outcome logs; repeats do not.
        ProtectDiagnostics.record(ProtectDiagnostics.Outcome.FAILED)
        val change = ProtectDiagnostics.record(ProtectDiagnostics.Outcome.OK)
        assertTrue(change!!.contains("outcome=OK"))
        assertNull(ProtectDiagnostics.record(ProtectDiagnostics.Outcome.OK))
        val fail = ProtectDiagnostics.record(ProtectDiagnostics.Outcome.FAILED)
        assertTrue(fail!!.contains("outcome=FAILED"))
    }
}

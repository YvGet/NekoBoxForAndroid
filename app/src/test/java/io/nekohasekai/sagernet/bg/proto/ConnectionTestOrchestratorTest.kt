package io.nekohasekai.sagernet.bg.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTestOrchestratorTest {

    private class Recorder {
        val calls = mutableListOf<String>()
        val logs = mutableListOf<String>()
        var now = 100L
    }

    private fun orchestrator(
        recorder: Recorder,
        outcomes: List<Result<Int>>,
        pending: Boolean = true,
    ): ConnectionTestOrchestrator {
        var index = 0
        return ConnectionTestOrchestrator(
            discardPendingHandshake = {
                recorder.calls += "discardPending"
                pending
            },
            attempt = {
                recorder.calls += "attempt"
                recorder.now += 1_234
                outcomes[index++].getOrThrow()
            },
            log = { recorder.logs += it },
            elapsedRealtime = { recorder.now },
        )
    }

    @Test
    fun oneAttemptRunsAfterDiscardingPendingHandshakeWithoutRetry() {
        val recorder = Recorder()

        val result = orchestrator(recorder, listOf(Result.success(42))).run()

        assertEquals(42, result)
        assertEquals(listOf("discardPending", "attempt"), recorder.calls)
        assertEquals(
            "connection test succeeded: totalMs=1234, resultMs=42, discardedPendingHandshake=true",
            recorder.logs.single(),
        )
    }

    @Test
    fun failureIsReportedAfterOneAttemptWithoutRetryOrReset() {
        val recorder = Recorder()
        val timedOut = Exception("Get \"http://cp.cloudflare.com/\": context deadline exceeded")

        val thrown = runCatching {
            orchestrator(recorder, listOf(Result.failure(timedOut))).run()
        }.exceptionOrNull()

        assertSame(timedOut, thrown)
        assertEquals(listOf("discardPending", "attempt", "discardPending"), recorder.calls)
        assertEquals(
            "connection test failed after 1234ms, discardedPendingHandshake=true, " +
                "discardedPendingAfterFailure=true: ${timedOut.message}",
            recorder.logs.single(),
        )
    }

    @Test
    fun noPendingHandshakeStillMakesExactlyOneAttempt() {
        val recorder = Recorder()

        val result = orchestrator(recorder, listOf(Result.success(7)), pending = false).run()

        assertEquals(7, result)
        assertEquals(listOf("discardPending", "attempt"), recorder.calls)
        assertTrue(recorder.logs.single().contains("discardedPendingHandshake=false"))
    }
}

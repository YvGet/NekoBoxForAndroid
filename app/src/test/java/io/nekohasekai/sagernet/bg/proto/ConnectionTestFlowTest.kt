package io.nekohasekai.sagernet.bg.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTestFlowTest {

    private class Recorder {
        val calls = mutableListOf<String>()
        val logs = mutableListOf<String>()
        var generation = 0
        var connected = true
        var now = 1_000L
    }

    private fun flow(
        recorder: Recorder,
        outcomes: List<Result<Int>>,
        timeoutMessage: String = "Timeout",
    ): ConnectionTestFlow {
        var index = 0
        return ConnectionTestFlow(
            currentGeneration = { recorder.generation },
            isConnected = { recorder.connected },
            isTimeout = { it.message == timeoutMessage },
            attempt = {
                recorder.calls += "attempt"
                recorder.now += 1_500
                outcomes[index++].getOrThrow()
            },
            elapsedRealtime = { recorder.now },
            log = { recorder.logs += it },
            onRetry = { recorder.calls += "onRetry" },
        )
    }

    @Test
    fun successOnFirstAttemptIsReportedWithElapsedTime() {
        val recorder = Recorder()

        val outcome = flow(recorder, listOf(Result.success(42))).run(generation = 0)

        assertEquals(ConnectionTestOutcome.Available(1_500, retried = false), outcome)
        assertEquals(listOf("attempt"), recorder.calls)
        assertTrue(recorder.logs.isEmpty())
    }

    @Test
    fun timeoutRetriesOnceAndReportsTotalElapsedTime() {
        val recorder = Recorder()
        val timeout = Exception("Timeout")

        val outcome = flow(recorder, listOf(Result.failure(timeout), Result.success(88))).run(generation = 0)

        assertEquals(ConnectionTestOutcome.Available(3_000, retried = true), outcome)
        assertEquals(listOf("attempt", "onRetry", "attempt"), recorder.calls)
        assertEquals(listOf("connection test timed out; retrying once"), recorder.logs)
    }

    @Test
    fun timeoutFollowedByTimeoutFailsWithoutFurtherRetry() {
        val recorder = Recorder()
        val first = Exception("Timeout")
        val second = Exception("Timeout")

        val outcome = flow(recorder, listOf(Result.failure(first), Result.failure(second))).run(generation = 0)

        assertEquals(ConnectionTestOutcome.Failed(second, retried = true), outcome)
        assertEquals(listOf("attempt", "onRetry", "attempt"), recorder.calls)
    }

    @Test
    fun nonTimeoutFailureIsNotRetried() {
        val recorder = Recorder()
        val refused = Exception("connection refused")

        val outcome = flow(recorder, listOf(Result.failure(refused))).run(generation = 0)

        assertEquals(ConnectionTestOutcome.Failed(refused, retried = false), outcome)
        assertEquals(listOf("attempt"), recorder.calls)
        assertTrue(recorder.logs.isEmpty())
    }

    @Test
    fun nodeSwitchDuringAttemptDiscardsResultAndSkipsRetry() {
        val recorder = Recorder()
        val timeout = Exception("Timeout")
        val outcomes = listOf<Result<Int>>(Result.failure(timeout))
        var index = 0
        val switching = ConnectionTestFlow(
            currentGeneration = { recorder.generation },
            isConnected = { recorder.connected },
            isTimeout = { it.message == "Timeout" },
            attempt = {
                recorder.calls += "attempt"
                // The box is replaced while the attempt is still running.
                recorder.generation = 1
                outcomes[index++].getOrThrow()
            },
            elapsedRealtime = { recorder.now },
            log = { recorder.logs += it },
        )

        val outcome = switching.run(generation = 0)

        assertEquals(ConnectionTestOutcome.Stale, outcome)
        assertEquals(listOf("attempt"), recorder.calls)
        assertTrue(recorder.logs.isEmpty())
    }

    @Test
    fun nodeSwitchDuringRetryDiscardsRetryResult() {
        val recorder = Recorder()
        val timeout = Exception("Timeout")
        var switched = false
        var index = 0
        val outcomes = listOf(Result.failure(timeout), Result.success(9))
        val switching = ConnectionTestFlow(
            currentGeneration = { if (switched) 1 else 0 },
            isConnected = { true },
            isTimeout = { it.message == "Timeout" },
            attempt = {
                recorder.calls += "attempt"
                if (index == 1) switched = true
                outcomes[index++].getOrThrow()
            },
            elapsedRealtime = { recorder.now },
            log = { recorder.logs += it },
        )

        val outcome = switching.run(generation = 0)

        assertEquals(ConnectionTestOutcome.Stale, outcome)
        assertEquals(listOf("attempt", "attempt"), recorder.calls)
    }

    @Test
    fun disconnectDuringAttemptIsReportedAsDisconnectedWithoutRetry() {
        val recorder = Recorder()
        val timeout = Exception("Timeout")
        val outcomes = listOf<Result<Int>>(Result.failure(timeout))
        var index = 0
        val flow = ConnectionTestFlow(
            currentGeneration = { 0 },
            isConnected = { recorder.connected },
            isTimeout = { it.message == "Timeout" },
            attempt = {
                recorder.calls += "attempt"
                recorder.connected = false
                outcomes[index++].getOrThrow()
            },
            elapsedRealtime = { recorder.now },
            log = { recorder.logs += it },
        )

        val outcome = flow.run(generation = 0)

        assertEquals(ConnectionTestOutcome.Disconnected, outcome)
        assertEquals(listOf("attempt"), recorder.calls)
        assertTrue(recorder.logs.isEmpty())
    }

    @Test
    fun successAfterDisconnectIsReportedAsDisconnected() {
        val recorder = Recorder()
        val outcomes = listOf(Result.success(5))
        var index = 0
        val flow = ConnectionTestFlow(
            currentGeneration = { 0 },
            isConnected = { recorder.connected },
            isTimeout = { false },
            attempt = {
                recorder.calls += "attempt"
                recorder.connected = false
                outcomes[index++].getOrThrow()
            },
            elapsedRealtime = { recorder.now },
            log = { recorder.logs += it },
        )

        assertEquals(ConnectionTestOutcome.Disconnected, flow.run(generation = 0))
    }

    @Test
    fun failureKeepsOriginalErrorIdentity() {
        val recorder = Recorder()
        val error = Exception("boom")

        val outcome = flow(recorder, listOf(Result.failure(error))).run(generation = 0)

        assertTrue(outcome is ConnectionTestOutcome.Failed)
        assertSame(error, (outcome as ConnectionTestOutcome.Failed).error)
    }
}

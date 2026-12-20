package io.nekohasekai.sagernet.bg.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTestRetryTest {

    private class ScriptedAttempts(private val outcomes: List<Result<Int>>) {
        val calls = mutableListOf<String>()
        private var index = 0

        fun attempt(): Int {
            calls += "attempt"
            return outcomes[index++].getOrThrow()
        }

        fun reset() {
            calls += "reset"
        }
    }

    private fun timeout() =
        Exception("Get \"http://cp.cloudflare.com/\": context deadline exceeded")

    private fun run(outcomes: List<Result<Int>>): Pair<Result<Int>, List<String>> {
        val scripted = ScriptedAttempts(outcomes)
        val logs = mutableListOf<String>()
        val result = runCatching {
            ConnectionTestRetry.run(
                attempt = scripted::attempt,
                reset = scripted::reset,
                describe = { it.message.orEmpty() },
                log = { logs += it },
            )
        }
        return result to scripted.calls
    }

    @Test
    fun successOnTheFirstAttemptDoesNotRetryOrReset() {
        val (result, calls) = run(listOf(Result.success(42)))

        assertEquals(42, result.getOrThrow())
        assertEquals(listOf("attempt"), calls)
    }

    @Test
    fun nonTimeoutFailureIsReportedWithoutRetry() {
        val refused = Exception("connection refused")
        val (result, calls) = run(listOf(Result.failure(refused)))

        assertSame(refused, result.exceptionOrNull())
        assertEquals(listOf("attempt"), calls)
    }

    @Test
    fun timeoutResetsBeforeTheFirstRetry() {
        val (result, calls) = run(listOf(Result.failure(timeout()), Result.success(17)))

        assertEquals(17, result.getOrThrow())
        assertEquals(listOf("attempt", "reset", "attempt"), calls)
    }

    @Test
    fun secondTimeoutResetsAgainBeforeTheThirdAttempt() {
        val (result, calls) = run(
            listOf(Result.failure(timeout()), Result.failure(timeout()), Result.success(21))
        )

        assertEquals(21, result.getOrThrow())
        assertEquals(listOf("attempt", "reset", "attempt", "reset", "attempt"), calls)
    }

    @Test
    fun finalTimeoutIsPropagatedAfterThreeAttempts() {
        val finalTimeout = timeout()
        val (result, calls) = run(
            listOf(Result.failure(timeout()), Result.failure(timeout()), Result.failure(finalTimeout))
        )

        assertSame(finalTimeout, result.exceptionOrNull())
        assertEquals(listOf("attempt", "reset", "attempt", "reset", "attempt"), calls)
    }

    @Test
    fun nonTimeoutFailureAfterResetStillGetsTheLastAttempt() {
        val refused = Exception("connection refused")
        val (result, calls) = run(
            listOf(Result.failure(timeout()), Result.failure(refused), Result.success(3))
        )

        assertEquals(3, result.getOrThrow())
        assertEquals(listOf("attempt", "reset", "attempt", "reset", "attempt"), calls)
    }

    @Test
    fun retryableDetectionMatchesExistingMessages() {
        assertTrue(ConnectionTestRetry.isRetryable("dial timeout"))
        assertTrue(ConnectionTestRetry.isRetryable("context deadline exceeded"))
        assertTrue(ConnectionTestRetry.isRetryable("Get \"http://cp.cloudflare.com/\": received a stateless reset"))
        assertTrue(!ConnectionTestRetry.isRetryable("connection refused"))
    }

    @Test
    fun statelessResetIsRetriedLikeATimeout() {
        val (result, calls) = run(
            listOf(
                Result.failure(Exception("Get \"http://cp.cloudflare.com/\": received a stateless reset")),
                Result.success(11),
            )
        )

        assertEquals(11, result.getOrThrow())
        assertEquals(listOf("attempt", "reset", "attempt"), calls)
    }

    @Test
    fun staleBoxIsNotRetriedOrReset() {
        val timedOut = timeout()
        val scripted = ScriptedAttempts(listOf(Result.failure(timedOut)))
        val result = runCatching {
            ConnectionTestRetry.run(
                attempt = scripted::attempt,
                reset = scripted::reset,
                describe = { it.message.orEmpty() },
                log = {},
                isCurrent = { false },
            )
        }

        assertSame(timedOut, result.exceptionOrNull())
        assertEquals(listOf("attempt"), scripted.calls)
    }

    @Test
    fun boxChangeAfterResetStopsBeforeResettingAgain() {
        val first = timeout()
        val second = timeout()
        val scripted = ScriptedAttempts(
            listOf(Result.failure(first), Result.failure(second), Result.success(99))
        )
        var current = true
        val result = runCatching {
            ConnectionTestRetry.run(
                attempt = scripted::attempt,
                reset = {
                    scripted.reset()
                    current = false
                },
                describe = { it.message.orEmpty() },
                log = {},
                isCurrent = { current },
            )
        }

        assertSame(second, result.exceptionOrNull())
        assertEquals(listOf("attempt", "reset", "attempt"), scripted.calls)
    }
}

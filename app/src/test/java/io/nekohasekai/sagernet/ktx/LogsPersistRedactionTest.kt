package io.nekohasekai.sagernet.ktx

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogsPersistRedactionTest {

    private val secret = "s3cret-node-password"
    private val line = """[Warning] [ConfigBuilder] outbound {"password":"$secret","server":"example.com"}"""

    @Test
    fun releaseLogLinesAreRedactedBeforePersist() {
        val out = Logs.persistedMessage(line, debug = false)
        assertFalse("credential leaked into persisted log: $out", out.contains(secret))
        assertTrue("redaction mask missing: $out", out.contains("***"))
        assertTrue("non-secret context must survive: $out", out.contains("example.com"))
    }

    @Test
    fun debugLogLinesStayVerbatimForLocalDiagnosis() {
        val out = Logs.persistedMessage(line, debug = true)
        assertTrue(out.contains(secret))
    }
}

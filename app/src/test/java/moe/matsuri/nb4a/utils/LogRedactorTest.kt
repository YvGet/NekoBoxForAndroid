package moe.matsuri.nb4a.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

    private fun assertRedacted(input: String, vararg secrets: String) {
        val out = LogRedactor.redact(input)
        for (secret in secrets) {
            assertFalse("secret leaked in: $out", out.contains(secret))
        }
        assertTrue("mask missing in: $out", out.contains("***"))
    }

    @Test
    fun redactsJsonConfigCredentials() {
        val config = """
            {"outbounds":[{"type":"vless","server":"example.com","server_port":443,
            "uuid":"123e4567-e89b-12d3-a456-426614174000","password":"s3cret-pass",
            "private_key":"aGVsbG8td29ybGQtcHJpdmF0ZS1rZXk=","token":"tok-abc-123"}]}
        """.trimIndent()
        assertRedacted(
            config,
            "123e4567-e89b-12d3-a456-426614174000",
            "s3cret-pass",
            "aGVsbG8td29ybGQtcHJpdmF0ZS1rZXk=",
            "tok-abc-123",
        )
        // Non-secret structure survives for debugging.
        val out = LogRedactor.redact(config)
        assertTrue(out.contains("example.com"))
        assertTrue(out.contains("\"type\":\"vless\""))
    }

    @Test
    fun redactsShareLinkUserinfo() {
        assertRedacted(
            "Try parse trojan link: trojan://my-password@example.com:443?sni=example.com#node",
            "my-password",
        )
        assertRedacted(
            "ss://YWVzLTI1Ni1nY206c2VjcmV0@example.com:8388#node",
            "YWVzLTI1Ni1nY206c2VjcmV0",
        )
    }

    @Test
    fun redactsSubscriptionUrlQuery() {
        assertRedacted(
            "fetch https://panel.example.com/sub?token=abcdef123456&flag=clash failed",
            "abcdef123456",
        )
    }

    @Test
    fun redactsBareAndYamlFields() {
        assertRedacted("password: hunter2\nserver: example.com", "hunter2")
        assertRedacted("uuid=123e4567-e89b-12d3-a456-426614174000 ok", "123e4567")
        assertRedacted("connecting 123e4567-e89b-12d3-a456-426614174000 now", "123e4567")
    }

    @Test
    fun redactsSettingsDumpCamelCaseKeys() {
        // Real export shape: CrashHandler header Settings dump, key: value
        // lines with camelCase compound key names.
        val dump = """
            Settings:
            localProxyPassword: FakePassw0rdValue1
            localProxyAuthNoticeShown: true
            mixedPort: 2080
            subscriptionToken=tok-xyz-789
        """.trimIndent()
        assertRedacted(dump, "FakePassw0rdValue1", "tok-xyz-789")
        val out = LogRedactor.redact(dump)
        assertTrue(out.contains("mixedPort: 2080"))
        assertTrue(out.contains("localProxyAuthNoticeShown: true"))
    }

    @Test
    fun leavesOrdinaryLogLinesAlone() {
        val line = "Network changed: wlan0 -> rmnet0, selector count 3"
        assertTrue(LogRedactor.redact(line) == line)
    }
}

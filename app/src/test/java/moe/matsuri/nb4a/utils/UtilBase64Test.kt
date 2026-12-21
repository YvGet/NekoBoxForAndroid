package moe.matsuri.nb4a.utils

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class UtilBase64Test {

    private val payload = "hello subscription \u4e2d\u6587".toByteArray()

    @Test
    fun urlSafeRoundTrip() {
        val encoded = Util.b64EncodeUrlSafe(payload)
        assertEquals(false, encoded.contains('+'))
        assertEquals(false, encoded.contains('/'))
        assertEquals(false, encoded.contains('='))
        assertArrayEquals(payload, Util.b64Decode(encoded))
    }

    @Test
    fun oneLineRoundTrip() {
        val encoded = Util.b64EncodeOneLine(payload)
        assertEquals(false, encoded.contains('\n'))
        assertArrayEquals(payload, Util.b64Decode(encoded))
    }

    @Test
    fun decodeToleratesNewlinesAndMissingPadding() {
        val encoded = Util.b64EncodeOneLine(payload).trimEnd('=')
        val wrapped = encoded.chunked(8).joinToString("\n")
        assertArrayEquals(payload, Util.b64Decode(wrapped))
    }

    @Test
    fun decodeAcceptsUrlSafeAlphabet() {
        // Bytes that produce '+' and '/' in the standard alphabet.
        val tricky = byteArrayOf(-5, -1, -2, 0x3f, 0x7f)
        val standard = Util.b64EncodeOneLine(tricky)
        val urlSafe = standard.replace('+', '-').replace('/', '_').trimEnd('=')
        assertArrayEquals(tricky, Util.b64Decode(urlSafe))
    }

    @Test
    fun decodeGarbageThrows() {
        try {
            Util.b64Decode("!!!")
            fail("expected IllegalStateException")
        } catch (expected: IllegalStateException) {
            assertEquals("Cannot decode base64", expected.message)
        }
    }
}

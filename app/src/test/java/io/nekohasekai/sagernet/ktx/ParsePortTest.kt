package io.nekohasekai.sagernet.ktx

import org.junit.Assert.assertEquals
import org.junit.Test

class ParsePortTest {

    @Test
    fun invalidValuesFallBackToTheProvidedDefault() {
        assertEquals(1080, parsePort(null, 1080))
        assertEquals(1080, parsePort("", 1080))
        assertEquals(1080, parsePort("not-a-port", 1080))
        assertEquals(1080, parsePort(" 8080", 1080))
        assertEquals(1080, parsePort("65536", 1080))
        assertEquals(1080, parsePort("-1", 1080))
    }

    @Test
    fun validValuesRespectBounds() {
        assertEquals(1080, parsePort("1080", 0))
        assertEquals(1025, parsePort("1025", 1080))
        assertEquals(65535, parsePort("65535", 1080))
        assertEquals(80, parsePort("80", 1080, min = 1))
        assertEquals(0, parsePort("0", 1080, min = 0))
    }
}

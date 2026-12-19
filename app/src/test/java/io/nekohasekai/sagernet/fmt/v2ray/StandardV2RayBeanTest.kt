package io.nekohasekai.sagernet.fmt.v2ray

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class StandardV2RayBeanTest {

    @Test
    fun defaultsMatchTheExpectedWireFormat() {
        val bean = VMessBean()
        bean.initializeDefaultValues()

        assertEquals("tcp", bean.type)
        assertEquals("auto", bean.encryption)
        assertEquals("127.0.0.1", bean.serverAddress)
        assertEquals(1080, bean.serverPort)
    }

    @Test
    fun h2AliasIsNormalizedToHttp() {
        val bean = VMessBean().apply { type = "h2" }
        bean.initializeDefaultValues()

        assertEquals("http", bean.type)
    }

    @Test
    fun typeNormalizationDoesNotDependOnDefaultLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val bean = VMessBean().apply { type = "QUIC" }
            bean.initializeDefaultValues()

            assertEquals("quic", bean.type)
        } finally {
            Locale.setDefault(previous)
        }
    }
}

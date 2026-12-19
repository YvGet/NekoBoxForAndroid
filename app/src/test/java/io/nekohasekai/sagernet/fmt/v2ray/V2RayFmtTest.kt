package io.nekohasekai.sagernet.fmt.v2ray

import org.junit.Assert.assertEquals
import org.junit.Test

class V2RayFmtTest {

    @Test
    fun vmessAutoSecurityDoesNotDowngradeToZeroOverTls() {
        val bean = VMessBean().apply {
            initializeDefaultValues()
            security = "tls"
            encryption = "auto"
        }
        assertEquals("aes-128-gcm", vmessSecurity(bean))
    }

    @Test
    fun vmessAutoSecurityIsKeptWithoutTls() {
        val bean = VMessBean().apply {
            initializeDefaultValues()
            security = "none"
            encryption = "auto"
        }
        assertEquals("auto", vmessSecurity(bean))
    }

    @Test
    fun vmessExplicitSecurityIsKept() {
        val bean = VMessBean().apply {
            initializeDefaultValues()
            security = "tls"
            encryption = "chacha20-poly1305"
        }
        assertEquals("chacha20-poly1305", vmessSecurity(bean))
    }
}

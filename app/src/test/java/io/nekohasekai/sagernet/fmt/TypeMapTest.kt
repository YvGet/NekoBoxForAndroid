package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.database.ProxyEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class TypeMapTest {

    @Test
    fun shadowTlsRoundTrips() {
        // P0-7 fixed: ShadowTLS has a TypeMap entry both ways, so its
        // universal link exports as sn://shadowtls?... and re-imports.
        assertEquals(ProxyEntity.TYPE_SHADOWTLS, TypeMap["shadowtls"])
        assertEquals("shadowtls", TypeMap.reversed[ProxyEntity.TYPE_SHADOWTLS])
    }

    @Test
    fun knownTypesRoundTrip() {
        for ((name, type) in TypeMap) {
            assertEquals(name, TypeMap.reversed[type])
        }
    }
}

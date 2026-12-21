package io.nekohasekai.sagernet.fmt

import io.nekohasekai.sagernet.database.ProxyEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypeMapTest {

    @Test
    fun shadowTlsMissingFromTypeMapBaseline() {
        // KNOWN BUG (P0-7): ShadowTLS has a ProxyEntity type but no TypeMap
        // entry, so its universal link exports as sn://null?...
        assertNull(TypeMap["shadowtls"])
        assertNull(TypeMap.reversed[ProxyEntity.TYPE_SHADOWTLS])
    }

    @Test
    fun knownTypesRoundTrip() {
        for ((name, type) in TypeMap) {
            assertEquals(name, TypeMap.reversed[type])
        }
    }
}

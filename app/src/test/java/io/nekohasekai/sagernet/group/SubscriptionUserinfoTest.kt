package io.nekohasekai.sagernet.group

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionUserinfoTest {

    @Test
    fun parsesStandardHeader() {
        val info = SubscriptionUserinfo.parse(
            "upload=1073741824; download=2147483648; total=10737418240; expire=1893456000"
        )!!
        assertEquals(3221225472L, info.used)
        assertEquals(7516192768L, info.remaining)
        assertEquals(30, info.usedPercent)
        assertEquals(1893456000L, info.expire)
        assertTrue(info.hasTraffic)
    }

    @Test
    fun toleratesSpacesFloatsAndNegatives() {
        val info = SubscriptionUserinfo.parse(
            "upload = 100.9; download=-50; total=1000.0; expire=0"
        )!!
        assertEquals(100L, info.used)
        assertEquals(900L, info.remaining)
        // expire=0 means "no expiry", not 1970-01-01.
        assertNull(info.expire)
    }

    @Test
    fun absentFieldsStayAbsent() {
        val info = SubscriptionUserinfo.parse("total=5000")!!
        assertEquals(0L, info.used)
        assertEquals(5000L, info.remaining)
        assertNull(info.expire)

        assertNull(SubscriptionUserinfo.parse(null))
        assertNull(SubscriptionUserinfo.parse(""))
        assertNull(SubscriptionUserinfo.parse("garbage"))
    }

    @Test
    fun expiredDetection() {
        val info = SubscriptionUserinfo.parse("expire=1000")!!
        assertTrue(info.isExpired(2000))
        assertFalse(info.isExpired(500))
        val noExpiry = SubscriptionUserinfo.parse("total=1")!!
        assertFalse(noExpiry.isExpired(Long.MAX_VALUE))
    }

    @Test
    fun updateIntervalParsing() {
        assertEquals(1440, SubscriptionUserinfo.parseUpdateIntervalMinutes("24"))
        assertEquals(90, SubscriptionUserinfo.parseUpdateIntervalMinutes("1.5"))
        // Clamped to WorkManager minimum and one week.
        assertEquals(15, SubscriptionUserinfo.parseUpdateIntervalMinutes("0.1"))
        assertEquals(10080, SubscriptionUserinfo.parseUpdateIntervalMinutes("720"))
        assertNull(SubscriptionUserinfo.parseUpdateIntervalMinutes(null))
        assertNull(SubscriptionUserinfo.parseUpdateIntervalMinutes("0"))
        assertNull(SubscriptionUserinfo.parseUpdateIntervalMinutes("abc"))
    }
}

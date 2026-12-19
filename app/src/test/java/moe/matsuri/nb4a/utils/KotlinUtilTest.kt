package moe.matsuri.nb4a.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class KotlinUtilTest {

    @Test
    fun byteCountsUseBinaryUnitsAtBoundaries() {
        assertEquals("0 Bytes", 0L.toBytesString())
        assertEquals("1023 Bytes", 1023L.toBytesString())
        assertEquals("1.00 KiB", 1024L.toBytesString())
        assertEquals("1.50 KiB", 1536L.toBytesString())
        assertEquals("1.00 MiB", (1024L * 1024).toBytesString())
        assertEquals("2.25 MiB", 2359296L.toBytesString())
        assertEquals("1.00 GiB", (1024L * 1024 * 1024).toBytesString())
    }

    @Test
    fun byteCountFormattingDoesNotDependOnDefaultLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("1.50 KiB", 1536L.toBytesString())
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun listByLineOrCommaTrimsAndDropsEmptyEntries() {
        assertEquals(
            listOf("one", "two", "three", "four"),
            " one, two \n three\r\n, four ".listByLineOrComma()
        )
        assertEquals(emptyList<String>(), " , \n ".listByLineOrComma())
        assertEquals(listOf("duplicate", "duplicate"), "duplicate\nduplicate".listByLineOrComma())
    }
}

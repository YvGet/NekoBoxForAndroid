package io.nekohasekai.sagernet.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DatabaseGuardTest {
    @Test
    fun snapshotCopiesDbAndSidecarsOnce() {
        val root = Files.createTempDirectory("dbguard").toFile()
        val db = File(root, "sager_net.db").apply { writeText("profile") }
        File(root, "sager_net.db-wal").writeText("wal")
        val cfg = File(root, "configuration.db").apply { writeText("settings") }
        val dir = File(root, "snap")
        val copied = DatabaseGuard.snapshotFiles(listOf(db, cfg), dir)
        assertEquals(
            setOf("sager_net.db", "sager_net.db-wal", "configuration.db"),
            copied.map { it.name }.toSet()
        )
        assertEquals("profile", File(dir, "sager_net.db").readText())
        // second run must not overwrite the pre-migration snapshot
        db.writeText("migrated")
        DatabaseGuard.snapshotFiles(listOf(db, cfg), dir)
        assertEquals("profile", File(dir, "sager_net.db").readText())
        assertTrue(File(dir, "configuration.db").isFile)
    }

    @Test
    fun snapshotSkipsMissingFiles() {
        val root = Files.createTempDirectory("dbguard2").toFile()
        val copied = DatabaseGuard.snapshotFiles(
            listOf(File(root, "nope.db")), File(root, "snap")
        )
        assertTrue(copied.isEmpty())
    }
}

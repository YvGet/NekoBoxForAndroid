package io.nekohasekai.sagernet

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the backup rules: proxy credentials must never be eligible for cloud
 * backup. sager_net.db stores node credentials and subscription URLs;
 * configuration.db stores the local proxy password and all settings.
 */
class BackupRulesTest {

    private fun xml(name: String): String {
        val candidates = listOf(
            File("src/main/res/xml/$name"),
            File("app/src/main/res/xml/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("cannot locate res/xml/$name from ${File(".").absolutePath}")
        return file.readText()
    }

    private fun block(xml: String, tag: String): String {
        val match = Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL).find(xml)
            ?: error("missing <$tag> block")
        return match.groupValues[1]
    }

    @Test
    fun cloudBackupExcludesCredentialDatabases() {
        val cloud = block(xml("backup_rules.xml"), "cloud-backup")
        assertFalse("cloud-backup must not include any file: $cloud", cloud.contains("<include"))
        for (db in listOf("sager_net.db", "configuration.db")) {
            assertTrue("cloud-backup must exclude $db", cloud.contains("path=\"$db\""))
            assertTrue(
                "cloud-backup exclusion of $db must be an <exclude>",
                Regex("<exclude[^>]*path=\"${Regex.escape(db)}\"").containsMatchIn(cloud),
            )
        }
    }

    @Test
    fun deviceTransferKeepsNodesAndSettings() {
        val transfer = block(xml("backup_rules.xml"), "device-transfer")
        for (db in listOf("sager_net.db", "configuration.db")) {
            assertTrue(
                "device-transfer must include $db",
                Regex("<include[^>]*path=\"${Regex.escape(db)}\"").containsMatchIn(transfer),
            )
        }
        assertFalse("device-transfer must not exclude credential databases", transfer.contains("<exclude"))
    }

    @Test
    fun legacyFullBackupExcludesCredentialDatabases() {
        val legacy = xml("backup_descriptor.xml")
        assertFalse("legacy backup must not include the databases", legacy.contains("<include"))
        for (db in listOf("sager_net.db", "configuration.db")) {
            assertTrue(
                "legacy backup must exclude $db",
                Regex("<exclude[^>]*path=\"${Regex.escape(db)}\"").containsMatchIn(legacy),
            )
        }
    }
}

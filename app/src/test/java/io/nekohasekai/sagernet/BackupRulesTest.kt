package io.nekohasekai.sagernet

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the backup rules: proxy credentials and settings must never be
 * eligible for cloud backup. sager_net.db stores node credentials and
 * subscription URLs; configuration.db stores the local proxy password and all
 * settings. Cloud backup excludes every domain (nothing is uploaded), while
 * device-to-device transfer still carries both databases.
 */
class BackupRulesTest {

    private val allDomains = listOf(
        "root",
        "file",
        "database",
        "sharedpref",
        "external",
        "device_root",
        "device_file",
        "device_database",
        "device_sharedpref",
    )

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

    private fun assertExcludesWholeDomain(block: String, domains: List<String>, label: String) {
        for (domain in domains) {
            assertTrue(
                "$label must exclude the whole $domain domain",
                Regex("<exclude[^>]*domain=\"${Regex.escape(domain)}\"[^>]*path=\"\\.\"").containsMatchIn(block),
            )
        }
    }

    @Test
    fun cloudBackupExcludesEveryDomain() {
        val cloud = block(xml("backup_rules.xml"), "cloud-backup")
        assertFalse("cloud-backup must not include any file: $cloud", cloud.contains("<include"))
        assertExcludesWholeDomain(cloud, allDomains, "cloud-backup")
        // Nothing in cloud backup means the credential databases cannot leak,
        // and no settings / profile data is uploaded either.
        assertTrue(cloud.contains("domain=\"database\""))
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
    fun legacyFullBackupExcludesEveryDomain() {
        val legacy = xml("backup_descriptor.xml")
        assertFalse("legacy backup must not include anything", legacy.contains("<include"))
        assertExcludesWholeDomain(legacy, allDomains, "legacy backup")
    }
}

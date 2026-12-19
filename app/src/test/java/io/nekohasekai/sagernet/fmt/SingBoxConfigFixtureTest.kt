package io.nekohasekai.sagernet.fmt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Feeds the sing-box 1.14 migration config samples to the matching CLI.
 *
 * CI has no sing-box binary, so this test is skipped there. Before a release
 * candidate is cut, set SING_BOX_CLI to the libcore-matching CLI and run it.
 */
class SingBoxConfigFixtureTest {

    private val fixtureDir = File("src/test/resources/config-check")

    @Test
    fun fixturesPassSingBoxCheck() {
        val cli = System.getenv("SING_BOX_CLI")?.takeIf { it.isNotBlank() }
        assumeTrue("Set SING_BOX_CLI to the matching sing-box CLI to run config checks", cli != null)

        val fixtures = fixtureDir.listFiles { file -> file.isFile && file.extension == "json" }
            ?.sortedBy { it.name }
            .orEmpty()
        assertTrue("No config fixtures found in ${fixtureDir.absolutePath}", fixtures.isNotEmpty())

        for (fixture in fixtures) {
            val process = ProcessBuilder(cli, "check", "-c", fixture.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            assertEquals(
                "sing-box check failed for ${fixture.name}:\n$output",
                0,
                exitCode,
            )
        }
    }
}

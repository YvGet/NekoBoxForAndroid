package io.nekohasekai.sagernet.database

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM contract for the exported Room schemas of [SagerDatabase].
 *
 * Any schema change bumps a version or edits a JSON file; this test makes the
 * expected column evolution explicit so a dropped/renamed column cannot slip
 * through unnoticed. The actual migration execution is covered by
 * [DatabaseMigrationTest].
 */
class DatabaseSchemaContractTest {

    private fun schema(version: Int): JSONObject {
        val relative = "schemas/io.nekohasekai.sagernet.database.SagerDatabase/$version.json"
        val candidates = listOf(File(relative), File("app/$relative"))
        val file = candidates.firstOrNull { it.isFile }
            ?: error("cannot locate $relative from ${File(".").absolutePath}")
        return JSONObject(file.readText()).getJSONObject("database")
    }

    private fun columns(db: JSONObject, table: String): Map<String, JSONObject> {
        val entities = db.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            if (entity.getString("tableName") == table) {
                val result = LinkedHashMap<String, JSONObject>()
                val fields = entity.getJSONArray("fields")
                for (j in 0 until fields.length()) {
                    val field = fields.getJSONObject(j)
                    result[field.getString("columnName")] = field
                }
                return result
            }
        }
        error("table $table not found")
    }

    private fun tableNames(db: JSONObject): Set<String> {
        val entities = db.getJSONArray("entities")
        val names = LinkedHashSet<String>()
        for (i in 0 until entities.length()) {
            names.add(entities.getJSONObject(i).getString("tableName"))
        }
        return names
    }

    @Test
    fun exportedSchemasMatchDeclaredVersions() {
        for (version in 1..6) {
            val db = schema(version)
            assertEquals(version, db.getInt("version"))
            assertEquals(setOf("proxy_groups", "proxy_entities", "rules"), tableNames(db))
        }
    }

    @Test
    fun version1HasNoSelectorOrNewBeanColumns() {
        val db = schema(1)
        val groupColumns = columns(db, "proxy_groups")
        assertFalse(groupColumns.containsKey("isSelector"))
        assertFalse(groupColumns.containsKey("frontProxy"))
        assertFalse(groupColumns.containsKey("landingProxy"))
        val entityColumns = columns(db, "proxy_entities")
        assertFalse(entityColumns.containsKey("shadowTLSBean"))
        assertFalse(entityColumns.containsKey("mieruBean"))
        assertFalse(entityColumns.containsKey("anyTLSBean"))
        assertFalse(columns(db, "rules").containsKey("config"))
    }

    @Test
    fun version2AddsSelectorFieldsAndShadowTlsBean() {
        val db = schema(2)
        val groupColumns = columns(db, "proxy_groups")
        assertTrue(groupColumns.containsKey("isSelector"))
        assertTrue(groupColumns.containsKey("frontProxy"))
        assertTrue(groupColumns.containsKey("landingProxy"))
        val entityColumns = columns(db, "proxy_entities")
        assertTrue(entityColumns.containsKey("shadowTLSBean"))
        assertFalse(entityColumns.containsKey("mieruBean"))
        assertFalse(columns(db, "rules").containsKey("config"))
    }

    @Test
    fun version3AddsMieruBean() {
        val entityColumns = columns(schema(3), "proxy_entities")
        assertTrue(entityColumns.containsKey("mieruBean"))
        assertTrue(entityColumns.containsKey("shadowTLSBean"))
        assertFalse(entityColumns.containsKey("anyTLSBean"))
    }

    @Test
    fun version6HasAnyTlsBeanAndRuleConfigDefault() {
        val db = schema(6)
        val entityColumns = columns(db, "proxy_entities")
        assertTrue(entityColumns.containsKey("anyTLSBean"))
        assertTrue(entityColumns.containsKey("mieruBean"))
        assertTrue(entityColumns.containsKey("shadowTLSBean"))
        val config = columns(db, "rules")["config"]
            ?: error("rules.config missing in v6")
        assertEquals("''", config.getString("defaultValue"))
    }
}

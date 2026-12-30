package io.nekohasekai.sagernet.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Executes the real Room migrations of [SagerDatabase] on SQLite under
 * Robolectric: an old-version database is built from the exported schema JSON
 * and then opened through Room, which applies MIGRATION_1_2, MIGRATION_2_3 and
 * the 3->4->5->6 auto migrations and validates the resulting schema.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DatabaseMigrationTest {

    private lateinit var context: Context
    private var room: SagerDatabase? = null

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase(DB)
    }

    @After
    fun tearDown() {
        room?.close()
        context.deleteDatabase(DB)
    }

    private fun schema(version: Int): JSONObject {
        val relative = "schemas/io.nekohasekai.sagernet.database.SagerDatabase/$version.json"
        val candidates = listOf(File(relative), File("app/$relative"))
        val file = candidates.firstOrNull { it.isFile }
            ?: error("cannot locate $relative from ${File(".").absolutePath}")
        return JSONObject(file.readText()).getJSONObject("database")
    }

    /** Builds a database file at [version] using the exported schema JSON, then seeds it. */
    private fun createDatabaseAtVersion(version: Int, seed: (SupportSQLiteDatabase) -> Unit) {
        val database = schema(version)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(DB)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        val entities = database.getJSONArray("entities")
                        for (i in 0 until entities.length()) {
                            val entity = entities.getJSONObject(i)
                            val table = entity.getString("tableName")
                            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                            val indices = entity.optJSONArray("indices")
                            if (indices != null) {
                                for (j in 0 until indices.length()) {
                                    val indexSql = indices.getJSONObject(j).optString("createSql")
                                    if (indexSql.isNotEmpty()) {
                                        db.execSQL(indexSql.replace("\${TABLE_NAME}", table))
                                    }
                                }
                            }
                        }
                        val queries = database.getJSONArray("setupQueries")
                        for (i in 0 until queries.length()) {
                            db.execSQL(queries.getString(i))
                        }
                        seed(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase
        helper.close()
    }

    /** Opens the file through Room, running migrations and schema validation. */
    private fun openThroughRoom(): SagerDatabase {
        val opened = Room.databaseBuilder(context, SagerDatabase::class.java, DB)
            .addMigrations(
                SagerDatabase.MIGRATION_1_2,
                SagerDatabase.MIGRATION_2_3,
                SagerDatabase.MIGRATION_4_5,
            )
            .allowMainThreadQueries()
            .build()
        opened.openHelper.writableDatabase
        room = opened
        return opened
    }

    private fun SagerDatabase.count(table: String): Int {
        openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getInt(0)
        }
    }

    @Test
    fun migrate1To6PreservesDataAndBackfillsDefaults() {
        createDatabaseAtVersion(1) { legacy ->
            legacy.execSQL(
                "INSERT INTO proxy_groups (id, userOrder, ungrouped, name, type, subscription, `order`) " +
                    "VALUES (1, 2, 0, 'group-a', 0, NULL, 0)"
            )
            legacy.execSQL(
                "INSERT INTO proxy_entities (id, groupId, type, userOrder, tx, rx, status, ping, uuid, error) " +
                    "VALUES (10, 1, 2, 3, 4, 5, 0, -1, 'entity-uuid', NULL)"
            )
            legacy.execSQL(
                "INSERT INTO rules (id, name, userOrder, enabled, domains, ip, port, sourcePort, network, source, protocol, outbound, packages) " +
                    "VALUES (1, 'rule-a', 0, 1, '[]', '', '', '', 'tcp,udp', '', '', 0, '[]')"
            )
        }

        val db = openThroughRoom()
        assertEquals(6, db.openHelper.writableDatabase.version)
        assertEquals(1, db.count("proxy_groups"))
        assertEquals(1, db.count("proxy_entities"))
        assertEquals(1, db.count("rules"))

        db.openHelper.readableDatabase
            .query("SELECT name, isSelector, frontProxy, landingProxy FROM proxy_groups WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("group-a", c.getString(0))
                assertEquals(0, c.getInt(1))
                assertEquals(-1, c.getInt(2))
                assertEquals(-1, c.getInt(3))
            }
        db.openHelper.readableDatabase
            .query("SELECT uuid, shadowTLSBean, mieruBean, anyTLSBean FROM proxy_entities WHERE id = 10")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("entity-uuid", c.getString(0))
                assertTrue(c.isNull(1))
                assertTrue(c.isNull(2))
                assertTrue(c.isNull(3))
            }
        db.openHelper.readableDatabase
            .query("SELECT name, config FROM rules WHERE id = 1")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("rule-a", c.getString(0))
                assertEquals("", c.getString(1))
            }
    }

    @Test
    fun migrate2To6KeepsSelectorValues() {
        createDatabaseAtVersion(2) { legacy ->
            legacy.execSQL(
                "INSERT INTO proxy_groups (id, userOrder, ungrouped, name, type, subscription, `order`, isSelector, frontProxy, landingProxy) " +
                    "VALUES (2, 0, 0, 'selector-group', 1, NULL, 0, 1, 5, 6)"
            )
            legacy.execSQL(
                "INSERT INTO proxy_entities (id, groupId, type, userOrder, tx, rx, status, ping, uuid, error) " +
                    "VALUES (20, 2, 2, 0, 0, 0, 0, -1, 'v2-uuid', NULL)"
            )
        }

        val db = openThroughRoom()
        db.openHelper.readableDatabase
            .query("SELECT name, isSelector, frontProxy, landingProxy FROM proxy_groups WHERE id = 2")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("selector-group", c.getString(0))
                assertEquals(1, c.getInt(1))
                assertEquals(5, c.getInt(2))
                assertEquals(6, c.getInt(3))
            }
        db.openHelper.readableDatabase
            .query("SELECT uuid, mieruBean FROM proxy_entities WHERE id = 20")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("v2-uuid", c.getString(0))
                assertTrue(c.isNull(1))
            }
    }

    @Test
    fun migrate3To6RunsAutoMigrations() {
        createDatabaseAtVersion(3) { legacy ->
            legacy.execSQL(
                "INSERT INTO rules (id, name, userOrder, enabled, domains, ip, port, sourcePort, network, source, protocol, outbound, packages) " +
                    "VALUES (1, 'rule-a', 0, 1, '[]', '', '', '', 'tcp,udp', '', '', 0, '[]')"
            )
            legacy.execSQL(
                "INSERT INTO proxy_entities (id, groupId, type, userOrder, tx, rx, status, ping, uuid, error) " +
                    "VALUES (30, 1, 2, 0, 0, 0, 0, -1, 'v3-uuid', NULL)"
            )
        }

        val db = openThroughRoom()
        assertEquals(1, db.count("rules"))
        assertEquals(1, db.count("proxy_entities"))
        db.openHelper.readableDatabase.query("SELECT name, config FROM rules WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("rule-a", c.getString(0))
            assertEquals("", c.getString(1))
        }
        db.openHelper.readableDatabase
            .query("SELECT uuid, anyTLSBean FROM proxy_entities WHERE id = 30")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("v3-uuid", c.getString(0))
                assertTrue(c.isNull(1))
            }
    }

    @Test
    fun migrate4To6AddsAnyTlsWithoutDefault() {
        createDatabaseAtVersion(4) { legacy ->
            legacy.execSQL(
                "INSERT INTO proxy_entities (id, groupId, type, userOrder, tx, rx, status, ping, uuid, error) " +
                    "VALUES (40, 1, 2, 0, 0, 0, 0, -1, 'v4-uuid', NULL)"
            )
        }

        val db = openThroughRoom()
        db.openHelper.readableDatabase
            .query("SELECT uuid, anyTLSBean FROM proxy_entities WHERE id = 40")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("v4-uuid", c.getString(0))
                assertTrue(c.isNull(1))
            }
        db.openHelper.readableDatabase
            .query("SELECT dflt_value FROM pragma_table_info('proxy_entities') WHERE name = 'anyTLSBean'")
            .use { c ->
                assertTrue(c.moveToFirst())
                assertTrue("anyTLSBean must not carry a default value", c.isNull(0))
            }
    }

    @Test
    fun freshInstallCreatesCurrentSchema() {
        val db = openThroughRoom()
        assertEquals(6, db.openHelper.writableDatabase.version)
        assertEquals(0, db.count("proxy_groups"))
        assertEquals(0, db.count("proxy_entities"))
        assertEquals(0, db.count("rules"))
    }

    companion object {
        private const val DB = "migration-test.db"
    }
}

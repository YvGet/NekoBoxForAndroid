package io.nekohasekai.sagernet.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.TypeConverters
import dev.matrix.roomigrant.GenerateRoomMigrations
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.fmt.KryoConverters
import io.nekohasekai.sagernet.fmt.gson.GsonConverters
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

@Database(
    entities = [ProxyGroup::class, ProxyEntity::class, RuleEntity::class],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 5, to = 6)
    ]
)
@TypeConverters(value = [KryoConverters::class, GsonConverters::class])
@GenerateRoomMigrations
abstract class SagerDatabase : RoomDatabase() {

    companion object {
        // v1 -> v2 added proxy_groups.isSelector/frontProxy/landingProxy (NOT NULL,
        // no schema default) and proxy_entities.shadowTLSBean. Recreate the group
        // table exactly as the v2 schema so Room identity validation passes, and
        // backfill the entity defaults (false / -1 / -1) for existing rows.
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE proxy_entities ADD COLUMN shadowTLSBean BLOB")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `proxy_groups_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`userOrder` INTEGER NOT NULL, `ungrouped` INTEGER NOT NULL, `name` TEXT, `type` INTEGER NOT NULL, " +
                        "`subscription` BLOB, `order` INTEGER NOT NULL, `isSelector` INTEGER NOT NULL, " +
                        "`frontProxy` INTEGER NOT NULL, `landingProxy` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO proxy_groups_new (id, userOrder, ungrouped, name, type, subscription, `order`, " +
                        "isSelector, frontProxy, landingProxy) SELECT id, userOrder, ungrouped, name, type, " +
                        "subscription, `order`, 0, -1, -1 FROM proxy_groups"
                )
                db.execSQL("DROP TABLE proxy_groups")
                db.execSQL("ALTER TABLE proxy_groups_new RENAME TO proxy_groups")
            }
        }

        // v2 -> v3 added the nullable proxy_entities.mieruBean column.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE proxy_entities ADD COLUMN mieruBean BLOB")
            }
        }

        // v4 -> v5 added the nullable proxy_entities.anyTLSBean column. Kept as
        // a manual migration instead of @AutoMigration(4, 5): the generated
        // auto migration emits "BLOB DEFAULT NULL", which does not match the
        // exported schema (no default) and makes Room's schema validation fail
        // when upgrading an existing database.
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE proxy_entities ADD COLUMN anyTLSBean BLOB")
            }
        }

        @OptIn(DelicateCoroutinesApi::class)
        @Suppress("EXPERIMENTAL_API_USAGE")
        val instance by lazy {
            SagerNet.application.getDatabasePath(Key.DB_PROFILE).parentFile?.mkdirs()
            Room.databaseBuilder(SagerNet.application, SagerDatabase::class.java, Key.DB_PROFILE)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_4_5)
                .setJournalMode(JournalMode.TRUNCATE)
                .allowMainThreadQueries()
                .enableMultiInstanceInvalidation()
                .setQueryExecutor { GlobalScope.launch { it.run() } }
                .build()
        }

        val groupDao get() = instance.groupDao()
        val proxyDao get() = instance.proxyDao()
        val rulesDao get() = instance.rulesDao()

    }

    abstract fun groupDao(): ProxyGroup.Dao
    abstract fun proxyDao(): ProxyEntity.Dao
    abstract fun rulesDao(): RuleEntity.Dao

}

package io.nekohasekai.sagernet.database

import android.content.Context
import android.util.Log
import io.nekohasekai.sagernet.BuildConfig
import io.nekohasekai.sagernet.Key
import io.nekohasekai.sagernet.database.preference.PublicDatabase
import java.io.File

/**
 * Data-layer stop-bleeding: Room must never silently wipe user data.
 *
 * SagerDatabase/PublicDatabase no longer use
 * fallbackToDestructiveMigration, so a missing migration or a downgrade
 * throws instead of deleting every profile/setting. This guard runs
 * before anything touches DataStore:
 * 1. snapshot the raw database files once per app version, before the
 *    first open that could migrate them;
 * 2. open both databases and record any failure instead of crashing
 *    in a loop;
 * 3. MainActivity then blocks with an export path (the snapshot) and
 *    downgrade guidance. Data stays on disk untouched.
 */
object DatabaseGuard {

    @Volatile
    var failure: Throwable? = null
        private set

    val failed: Boolean get() = failure != null

    fun snapshotDir(context: Context): File =
        File(context.filesDir, "db-snapshots/${BuildConfig.VERSION_CODE}")

    internal fun snapshotFiles(
        dbFiles: List<File>,
        dir: File
    ): List<File> {
        if (dir.exists()) return dir.listFiles()?.toList().orEmpty()
        dir.mkdirs()
        val copied = mutableListOf<File>()
        for (src in dbFiles) {
            for (suffix in listOf("", "-wal", "-shm", "-journal")) {
                val f = File(src.path + suffix)
                if (f.isFile) {
                    val dst = File(dir, f.name)
                    f.copyTo(dst, overwrite = false)
                    copied += dst
                }
            }
        }
        return copied
    }

    /** Returns true when both databases open cleanly. */
    fun check(context: Context): Boolean {
        if (failed) return false
        return try {
            snapshotFiles(
                listOf(
                    context.getDatabasePath(Key.DB_PROFILE),
                    context.getDatabasePath(Key.DB_PUBLIC)
                ),
                snapshotDir(context)
            )
            PublicDatabase.instance.openHelper.writableDatabase
            SagerDatabase.instance.openHelper.writableDatabase
            true
        } catch (e: Exception) {
            // IllegalStateException (missing migration / downgrade) or
            // SQLiteException (corrupt file): preserve, do not wipe.
            Log.e("DatabaseGuard", "database open failed, data preserved", e)
            failure = e
            false
        }
    }
}

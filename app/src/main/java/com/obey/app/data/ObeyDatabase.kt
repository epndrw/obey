package com.obey.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.obey.app.data.apps.AppDao
import com.obey.app.data.apps.AppPrefsEntity
import com.obey.app.data.apps.CachedAppEntity
import com.obey.app.data.limits.AppLimitEntity
import com.obey.app.data.limits.AppUsageDailyEntity
import com.obey.app.data.limits.BypassGrantEntity
import com.obey.app.data.limits.LimitsDao
import com.obey.app.data.reader.DailyReadingEntity
import com.obey.app.data.reader.ReaderDao
import com.obey.app.data.reader.ReadingProgressEntity
import com.obey.app.data.theme.LegibilityCacheEntity
import com.obey.app.data.theme.SavedVerseEntity
import com.obey.app.data.theme.VerseFolderEntity
import com.obey.app.data.theme.ThemeDao
import com.obey.app.data.verse.VerseCorpusEntity
import com.obey.app.data.verse.VerseDao
import com.obey.app.data.verse.VerseHistoryEntity

@Database(
    entities = [
        CachedAppEntity::class,
        AppPrefsEntity::class,
        VerseCorpusEntity::class,
        VerseHistoryEntity::class,
        LegibilityCacheEntity::class,
        SavedVerseEntity::class,
        VerseFolderEntity::class,
        ReadingProgressEntity::class,
        DailyReadingEntity::class,
        AppLimitEntity::class,
        AppUsageDailyEntity::class,
        BypassGrantEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class ObeyDatabase : RoomDatabase() {

    abstract fun appDao(): AppDao

    abstract fun verseDao(): VerseDao

    abstract fun themeDao(): ThemeDao

    abstract fun readerDao(): ReaderDao

    abstract fun limitsDao(): LimitsDao

    companion object {
        /**
         * v1 -> v2 adds the verse tables. A real migration rather than
         * destructive fallback: v1 already holds the user's renames, hides and
         * favourites, and losing those on upgrade would be indefensible.
         */
        /** Folders for saved verses. Additive: nothing already saved is touched. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS verse_folders (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL("ALTER TABLE saved_verses ADD COLUMN folderId INTEGER")
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS verse_corpus (
                        verseId TEXT NOT NULL PRIMARY KEY,
                        book TEXT NOT NULL,
                        bookNumber INTEGER NOT NULL,
                        chapter INTEGER NOT NULL,
                        verseStart INTEGER NOT NULL,
                        verseEnd INTEGER NOT NULL,
                        pool TEXT NOT NULL,
                        tags TEXT NOT NULL,
                        weight REAL NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS verse_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        verseId TEXT NOT NULL,
                        shownAt INTEGER NOT NULL,
                        surface TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_verse_history_verseId ON verse_history(verseId)",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_verse_history_shownAt ON verse_history(shownAt)",
                )
            }
        }

        /** v2 -> v3 adds the legibility cache and saved verses. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS legibility_cache (
                        cacheKey TEXT NOT NULL PRIMARY KEY,
                        tone TEXT NOT NULL,
                        scrimAlpha REAL NOT NULL,
                        blurRadiusDp REAL NOT NULL,
                        contrastRatio REAL NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_verses (
                        verseId TEXT NOT NULL PRIMARY KEY,
                        savedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * v3 -> v4 adds the reader tables and widens saved_verses with the
         * reference columns and a note. The new saved_verses columns are
         * nullable/defaulted so existing rows survive untouched.
         */
        /** v4 -> v5 adds the focus-limits tables. Nothing existing is touched. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_limits (
                        packageName TEXT NOT NULL PRIMARY KEY,
                        limitSeconds INTEGER NOT NULL,
                        enabled INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_usage_daily (
                        packageName TEXT NOT NULL,
                        epochDay INTEGER NOT NULL,
                        secondsUsed INTEGER NOT NULL,
                        PRIMARY KEY(packageName, epochDay)
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bypass_grants (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packageName TEXT NOT NULL,
                        expiresAt INTEGER NOT NULL,
                        reason TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_bypass_grants_packageName ON bypass_grants(packageName)",
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_bypass_grants_expiresAt ON bypass_grants(expiresAt)",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS reading_progress (
                        bookNumber INTEGER NOT NULL PRIMARY KEY,
                        chapter INTEGER NOT NULL,
                        verse INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_reading (
                        epochDay INTEGER NOT NULL PRIMARY KEY,
                        seconds INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                for (column in listOf(
                    "bookNumber INTEGER NOT NULL DEFAULT 0",
                    "chapter INTEGER NOT NULL DEFAULT 0",
                    "verseStart INTEGER NOT NULL DEFAULT 0",
                    "verseEnd INTEGER NOT NULL DEFAULT 0",
                    "note TEXT",
                )) {
                    connection.execSQL("ALTER TABLE saved_verses ADD COLUMN $column")
                }
            }
        }

        fun create(context: Context): ObeyDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ObeyDatabase::class.java,
                "obey.db",
            )
                .addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                )
                .build()
    }
}

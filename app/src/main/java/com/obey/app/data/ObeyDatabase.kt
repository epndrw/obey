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
import com.obey.app.data.theme.LegibilityCacheEntity
import com.obey.app.data.theme.SavedVerseEntity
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
    ],
    version = 3,
    exportSchema = false,
)
abstract class ObeyDatabase : RoomDatabase() {

    abstract fun appDao(): AppDao

    abstract fun verseDao(): VerseDao

    abstract fun themeDao(): ThemeDao

    companion object {
        /**
         * v1 -> v2 adds the verse tables. A real migration rather than
         * destructive fallback: v1 already holds the user's renames, hides and
         * favourites, and losing those on upgrade would be indefensible.
         */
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

        fun create(context: Context): ObeyDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ObeyDatabase::class.java,
                "obey.db",
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}

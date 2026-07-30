package com.obey.app.data.verse

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

/**
 * Read-only access to the bundled Bible.
 *
 * The asset is a pre-built SQLite file (books / chapters / verses + an FTS4
 * index). SQLite cannot read a compressed asset in place, so it is copied to the
 * app's database directory once on first launch and opened from there.
 *
 * Deliberately not Room: the schema is fixed, shipped pre-populated, and
 * includes a virtual FTS table that Room would need awkward handling for.
 */
class BibleTextSource(private val context: Context) {

    private var database: SQLiteDatabase? = null

    private val databaseFile: File
        get() = context.getDatabasePath(DATABASE_NAME)

    /** Copies the asset across if absent. Safe to call repeatedly. */
    fun ensureImported(): Boolean {
        val target = databaseFile
        if (target.exists() && target.length() > 0) return true

        return runCatching {
            target.parentFile?.mkdirs()
            // Copy to a temp file first so an interrupted copy can't leave a
            // truncated database that later looks "already imported".
            val temp = File(target.parentFile, "$DATABASE_NAME.tmp")
            context.assets.open(ASSET_PATH).use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            check(temp.renameTo(target)) { "could not move imported Bible into place" }
            true
        }.getOrElse { error ->
            Log.e(TAG, "Bible import failed", error)
            false
        }
    }

    private fun open(): SQLiteDatabase? {
        database?.let { if (it.isOpen) return it }
        if (!ensureImported()) return null
        return runCatching {
            SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
        }.onFailure { Log.e(TAG, "Bible open failed", it) }
            .getOrNull()
            ?.also { database = it }
    }

    /** Joined text of a verse range, or null if the reference doesn't resolve. */
    fun textFor(
        bookNumber: Int,
        chapter: Int,
        verseStart: Int,
        verseEnd: Int,
        translation: String = DEFAULT_TRANSLATION,
    ): String? {
        val db = open() ?: return null
        return db.rawQuery(
            """
            SELECT v.text FROM verses v
            JOIN translations t ON t.id = v.translation_id
            WHERE t.code = ? AND v.book_number = ? AND v.chapter = ?
              AND v.verse BETWEEN ? AND ?
            ORDER BY v.verse
            """.trimIndent(),
            arrayOf(
                translation, bookNumber.toString(), chapter.toString(),
                verseStart.toString(), verseEnd.toString(),
            ),
        ).use { cursor ->
            val parts = buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
            parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
        }
    }

    /** Canonical display name for a book number, e.g. 50 -> "Philippians". */
    fun bookName(bookNumber: Int, translation: String = DEFAULT_TRANSLATION): String? {
        val db = open() ?: return null
        return db.rawQuery(
            """
            SELECT b.name FROM books b
            JOIN translations t ON t.id = b.translation_id
            WHERE t.code = ? AND b.number = ?
            """.trimIndent(),
            arrayOf(translation, bookNumber.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    fun close() {
        database?.takeIf { it.isOpen }?.close()
        database = null
    }

    companion object {
        const val DEFAULT_TRANSLATION = "WEB"
        private const val DATABASE_NAME = "bible.db"
        private const val ASSET_PATH = "bible/bible.db"
        private const val TAG = "BibleTextSource"
    }
}

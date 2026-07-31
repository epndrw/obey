package com.obey.app.data.verse

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

/** One verse inside a chapter. */
data class ChapterVerse(val number: Int, val text: String)

/** A book as listed in the picker. */
data class BibleBook(
    val number: Int,
    val name: String,
    val testament: String,
    val chapterCount: Int,
)

/** A bare reference, used for search results. */
data class VerseRef(val bookNumber: Int, val chapter: Int, val verse: Int)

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

    /** Every verse of a chapter, in order. Backs the reader. */
    fun chapter(
        bookNumber: Int,
        chapter: Int,
        translation: String = DEFAULT_TRANSLATION,
    ): List<ChapterVerse> {
        val db = open() ?: return emptyList()
        return db.rawQuery(
            """
            SELECT v.verse, v.text FROM verses v
            JOIN translations t ON t.id = v.translation_id
            WHERE t.code = ? AND v.book_number = ? AND v.chapter = ?
            ORDER BY v.verse
            """.trimIndent(),
            arrayOf(translation, bookNumber.toString(), chapter.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(ChapterVerse(cursor.getInt(0), cursor.getString(1)))
                }
            }
        }
    }

    /** How many chapters a book has; used for previous/next boundaries. */
    fun chapterCount(
        bookNumber: Int,
        translation: String = DEFAULT_TRANSLATION,
    ): Int {
        val db = open() ?: return 0
        return db.rawQuery(
            """
            SELECT COUNT(*) FROM chapters c
            JOIN books b ON b.id = c.book_id
            JOIN translations t ON t.id = b.translation_id
            WHERE t.code = ? AND b.number = ?
            """.trimIndent(),
            arrayOf(translation, bookNumber.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
    }

    /** All books in canonical order, for the picker. */
    fun books(translation: String = DEFAULT_TRANSLATION): List<BibleBook> {
        val db = open() ?: return emptyList()
        return db.rawQuery(
            """
            SELECT b.number, b.name, b.testament,
                   (SELECT COUNT(*) FROM chapters c WHERE c.book_id = b.id)
            FROM books b
            JOIN translations t ON t.id = b.translation_id
            WHERE t.code = ?
            ORDER BY b.number
            """.trimIndent(),
            arrayOf(translation),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        BibleBook(
                            number = cursor.getInt(0),
                            name = cursor.getString(1),
                            testament = cursor.getString(2),
                            chapterCount = cursor.getInt(3),
                        ),
                    )
                }
            }
        }
    }

    /** Translations present in the bundled database. */
    fun translations(): List<String> {
        val db = open() ?: return listOf(DEFAULT_TRANSLATION)
        return db.rawQuery("SELECT code FROM translations ORDER BY id", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }.ifEmpty { listOf(DEFAULT_TRANSLATION) }
    }

    /**
     * Full-text search, returning references rather than text.
     *
     * Uses the FTS4 index shipped with the database. Callers intersect the
     * result with whatever set they care about (e.g. saved verses).
     */
    fun searchReferences(
        query: String,
        limit: Int = 500,
        translation: String = DEFAULT_TRANSLATION,
    ): List<VerseRef> {
        val db = open() ?: return emptyList()
        val sanitised = query.trim().ifEmpty { return emptyList() }
        // FTS MATCH treats punctuation as syntax; quote so user input is literal.
        val matchArg = "\"${sanitised.replace("\"", "")}\"*"

        return runCatching {
            db.rawQuery(
                """
                SELECT v.book_number, v.chapter, v.verse
                FROM verses_fts f
                JOIN verses v ON v.id = f.docid
                JOIN translations t ON t.id = v.translation_id
                WHERE verses_fts MATCH ? AND t.code = ?
                LIMIT ?
                """.trimIndent(),
                arrayOf(matchArg, translation, limit.toString()),
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(VerseRef(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2)))
                    }
                }
            }
        }.onFailure { Log.w(TAG, "FTS query failed for '$query'", it) }.getOrElse { emptyList() }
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

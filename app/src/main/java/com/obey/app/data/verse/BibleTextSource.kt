package com.obey.app.data.verse

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

private fun String.removePrefixOrNull(prefix: String): String? =
    if (startsWith(prefix)) removePrefix(prefix) else null

private fun String.removeSuffixOrNull(suffix: String): String? =
    if (endsWith(suffix)) removeSuffix(suffix) else null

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
 * Read-only access to the Bible, in whichever language is installed.
 *
 * One SQLite file per translation, named bible_<CODE>.db in the app's database
 * directory. English is bundled as an asset and copied across on first launch;
 * every other language arrives as a downloaded pack. Keeping them in separate
 * files (rather than many translations in one) is what makes a language
 * individually deletable, which is the whole point of downloading them.
 *
 * Deliberately not Room: the schema is fixed, shipped pre-populated, and
 * includes a virtual FTS table that Room would need awkward handling for.
 */
class BibleTextSource(private val context: Context) {

    /** Open handles per translation code. Opened lazily, closed together. */
    private val databases = mutableMapOf<String, SQLiteDatabase>()

    fun databaseFile(translation: String): File =
        context.getDatabasePath(fileNameFor(translation))

    /** True once a language's Bible is present on disk and usable. */
    fun isInstalled(translation: String): Boolean {
        if (translation == DEFAULT_TRANSLATION) return ensureImported()
        return databaseFile(translation).let { it.exists() && it.length() > 0 }
    }

    /** Every translation with a file on disk, English always included. */
    fun installedTranslations(): List<String> {
        val dir = databaseFile(DEFAULT_TRANSLATION).parentFile ?: return listOf(DEFAULT_TRANSLATION)
        return dir.list().orEmpty()
            .mapNotNull { name ->
                name.removePrefixOrNull(FILE_PREFIX)?.removeSuffixOrNull(FILE_SUFFIX)
            }
            .plus(DEFAULT_TRANSLATION)
            .distinct()
    }

    /** Frees the space a downloaded language occupies. English is never removable. */
    fun deletePack(translation: String): Boolean {
        if (translation == DEFAULT_TRANSLATION) return false
        databases.remove(translation)?.takeIf { it.isOpen }?.close()
        return databaseFile(translation).delete()
    }

    /** Copies the bundled English asset across if absent. Safe to call repeatedly. */
    fun ensureImported(): Boolean {
        val target = databaseFile(DEFAULT_TRANSLATION)
        if (target.exists() && target.length() > 0) return true

        // Installs from before languages existed have the Bible under its old
        // name. Move it rather than unpacking 8.5 MB again.
        val legacy = context.getDatabasePath(LEGACY_DATABASE_NAME)
        if (legacy.exists() && legacy.length() > 0 && legacy.renameTo(target)) return true

        return runCatching {
            target.parentFile?.mkdirs()
            // Copy to a temp file first so an interrupted copy can't leave a
            // truncated database that later looks "already imported".
            val temp = File(target.parentFile, "${'$'}{target.name}.tmp")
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

    private fun open(translation: String): SQLiteDatabase? {
        databases[translation]?.let { if (it.isOpen) return it else databases.remove(translation) }
        if (translation == DEFAULT_TRANSLATION && !ensureImported()) return null
        val file = databaseFile(translation)
        if (!file.exists() || file.length() == 0L) return null

        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        }.onFailure { Log.e(TAG, "Bible open failed for ${'$'}translation", it) }
            .getOrNull()
            ?.also { databases[translation] = it }
    }

    /**
     * Joined text of a verse range, or null if the reference doesn't resolve.
     *
     * Falls back to English when the active translation has no such verse.
     * Older translations occasionally omit a verse the curated corpus points at,
     * and a blank home screen is far worse than a verse in the wrong language.
     */
    fun textFor(
        bookNumber: Int,
        chapter: Int,
        verseStart: Int,
        verseEnd: Int,
        translation: String = DEFAULT_TRANSLATION,
    ): String? {
        rawTextFor(bookNumber, chapter, verseStart, verseEnd, translation)?.let { return it }
        if (translation == DEFAULT_TRANSLATION) return null
        return rawTextFor(bookNumber, chapter, verseStart, verseEnd, DEFAULT_TRANSLATION)
    }

    private fun rawTextFor(
        bookNumber: Int,
        chapter: Int,
        verseStart: Int,
        verseEnd: Int,
        translation: String,
    ): String? {
        val db = open(translation) ?: return null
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
        val db = open(translation) ?: return emptyList()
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
        val db = open(translation) ?: return 0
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
        val db = open(translation) ?: return emptyList()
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
        val db = open(DEFAULT_TRANSLATION) ?: return listOf(DEFAULT_TRANSLATION)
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
        val db = open(translation) ?: return emptyList()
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

    /**
     * Display name for a book number, in the active translation's language:
     * 50 -> "Philippians", or "Filipským" once the Czech pack is installed.
     * This is why references translate without a separate book-name table.
     */
    fun bookName(bookNumber: Int, translation: String = DEFAULT_TRANSLATION): String? {
        rawBookName(bookNumber, translation)?.let { return it }
        if (translation == DEFAULT_TRANSLATION) return null
        return rawBookName(bookNumber, DEFAULT_TRANSLATION)
    }

    private fun rawBookName(bookNumber: Int, translation: String): String? {
        val db = open(translation) ?: return null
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
        databases.values.forEach { if (it.isOpen) it.close() }
        databases.clear()
    }

    companion object {
        const val DEFAULT_TRANSLATION = "WEB"

        /** bible_BKR.db, bible_WEB.db, … */
        fun fileNameFor(translation: String): String = "$FILE_PREFIX$translation$FILE_SUFFIX"

        private const val FILE_PREFIX = "bible_"
        private const val FILE_SUFFIX = ".db"

        /** What the single bundled Bible was called before languages existed. */
        private const val LEGACY_DATABASE_NAME = "bible.db"
        private const val ASSET_PATH = "bible/bible.db"
        private const val TAG = "BibleTextSource"
    }
}

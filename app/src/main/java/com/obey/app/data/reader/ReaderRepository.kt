package com.obey.app.data.reader

import com.obey.app.data.theme.SavedVerseEntity
import com.obey.app.data.theme.VerseFolderEntity
import com.obey.app.data.theme.ThemeDao
import com.obey.app.data.verse.BibleBook
import com.obey.app.data.verse.BibleTextSource
import com.obey.app.data.verse.ChapterVerse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** A chapter ready to render. */
data class ChapterContent(
    val bookNumber: Int,
    val bookName: String,
    val chapter: Int,
    val chapterCount: Int,
    val verses: List<ChapterVerse>,
)

/** A saved verse with its resolved text. */
data class SavedVerse(
    val verseId: String,
    val reference: String,
    val text: String,
    val note: String?,
    val savedAt: Long,
    val bookNumber: Int,
    val chapter: Int,
    val verseStart: Int,
    /** Null when the verse sits in no folder. */
    val folderId: Long? = null,
)

/** A user-made grouping, with how many verses are filed under it. */
data class VerseFolder(val id: Long, val name: String, val count: Int)

class ReaderRepository(
    private val dao: ReaderDao,
    private val themeDao: ThemeDao,
    private val bible: BibleTextSource,
) {

    suspend fun books(translation: String): List<BibleBook> =
        withContext(Dispatchers.IO) { bible.books(translation) }

    suspend fun translations(): List<String> =
        withContext(Dispatchers.IO) { bible.translations() }

    suspend fun chapter(
        bookNumber: Int,
        chapter: Int,
        translation: String,
    ): ChapterContent? = withContext(Dispatchers.IO) {
        val verses = bible.chapter(bookNumber, chapter, translation)
        if (verses.isEmpty()) return@withContext null
        ChapterContent(
            bookNumber = bookNumber,
            bookName = bible.bookName(bookNumber, translation) ?: "",
            chapter = chapter,
            chapterCount = bible.chapterCount(bookNumber, translation),
            verses = verses,
        )
    }

    // ---- reading position --------------------------------------------------

    suspend fun saveProgress(bookNumber: Int, chapter: Int, verse: Int) =
        withContext(Dispatchers.IO) {
            dao.upsertProgress(
                ReadingProgressEntity(bookNumber, chapter, verse, System.currentTimeMillis()),
            )
        }

    suspend fun progressFor(bookNumber: Int): ReadingProgressEntity? =
        withContext(Dispatchers.IO) { dao.progressFor(bookNumber) }

    suspend fun mostRecentProgress(): ReadingProgressEntity? =
        withContext(Dispatchers.IO) { dao.mostRecentProgress() }

    // ---- reading time ------------------------------------------------------

    /** Attribute [seconds] to the day they were read on. */
    suspend fun addReadingSeconds(
        seconds: Long,
        date: LocalDate = LocalDate.now(),
    ) = withContext(Dispatchers.IO) {
        if (seconds <= 0) return@withContext
        dao.addSeconds(date.toEpochDay(), seconds)
    }

    suspend fun readingSecondsToday(date: LocalDate = LocalDate.now()): Long =
        withContext(Dispatchers.IO) { dao.secondsOn(date.toEpochDay()) ?: 0L }

    fun observeReadingSecondsToday(date: LocalDate = LocalDate.now()): Flow<Long?> =
        dao.observeSecondsOn(date.toEpochDay())

    // ---- saved verses ------------------------------------------------------

    suspend fun save(
        verseId: String,
        bookNumber: Int,
        chapter: Int,
        verseStart: Int,
        verseEnd: Int,
    ) = withContext(Dispatchers.IO) {
        themeDao.saveVerse(
            SavedVerseEntity(
                verseId = verseId,
                savedAt = System.currentTimeMillis(),
                bookNumber = bookNumber,
                chapter = chapter,
                verseStart = verseStart,
                verseEnd = verseEnd,
            ),
        )
    }

    suspend fun unsave(verseId: String) = withContext(Dispatchers.IO) {
        themeDao.unsaveVerse(verseId)
    }

    // ---- folders -----------------------------------------------------------

    /** Folders with live counts, so the picker can show what is in each. */
    val folders: Flow<List<VerseFolder>> =
        combine(themeDao.observeFolders(), themeDao.observeSaved()) { folders, saved ->
            folders.map { folder ->
                VerseFolder(
                    id = folder.id,
                    name = folder.name,
                    count = saved.count { it.folderId == folder.id },
                )
            }
        }

    suspend fun createFolder(name: String): Long = withContext(Dispatchers.IO) {
        themeDao.insertFolder(
            VerseFolderEntity(name = name.trim(), createdAt = System.currentTimeMillis()),
        )
    }

    suspend fun renameFolder(id: Long, name: String) = withContext(Dispatchers.IO) {
        themeDao.renameFolder(id, name.trim())
    }

    /** Removes the folder; the verses inside it survive, just unfiled. */
    suspend fun deleteFolder(id: Long) = withContext(Dispatchers.IO) {
        themeDao.deleteFolder(id)
    }

    suspend fun moveToFolder(verseId: String, folderId: Long?) = withContext(Dispatchers.IO) {
        themeDao.setVerseFolder(verseId, folderId)
    }

    suspend fun setNote(verseId: String, note: String?) = withContext(Dispatchers.IO) {
        themeDao.setNote(verseId, note?.takeIf { it.isNotBlank() })
    }

    /** Saved verses, newest first, with text resolved from the bundled Bible. */
    suspend fun savedVerses(translation: String): List<SavedVerse> =
        withContext(Dispatchers.IO) {
            themeDao.allSaved().mapNotNull { it.toSavedVerse(translation) }
        }

    /**
     * Full-text search across saved verses.
     *
     * Runs the query through the FTS4 index in the Bible database, then keeps
     * only the saved verses whose range contains a hit. Searching the index and
     * intersecting is far cheaper than resolving and scanning every saved verse,
     * and it gives real FTS behaviour (stemming, prefix matching) rather than a
     * naive substring test.
     */
    suspend fun searchSaved(query: String, translation: String): List<SavedVerse> =
        withContext(Dispatchers.IO) {
            val saved = themeDao.allSaved()
            if (query.isBlank()) return@withContext saved.mapNotNull { it.toSavedVerse(translation) }

            val hits = bible.searchReferences(query, translation = translation)
                .groupBy { it.bookNumber to it.chapter }

            saved.filter { entity ->
                // A saved entry may span several verses; any hit inside counts.
                hits[entity.bookNumber to entity.chapter]
                    ?.any { it.verse in entity.verseStart..entity.verseEnd } == true ||
                    entity.note?.contains(query, ignoreCase = true) == true
            }.mapNotNull { it.toSavedVerse(translation) }
        }

    private fun SavedVerseEntity.toSavedVerse(translation: String): SavedVerse? {
        // Rows saved before v4 have no reference columns; skip rather than crash.
        if (bookNumber == 0) return null
        val text = bible.textFor(bookNumber, chapter, verseStart, verseEnd, translation)
            ?: return null
        val bookName = bible.bookName(bookNumber, translation) ?: return null
        val reference = if (verseStart == verseEnd) {
            "$bookName $chapter:$verseStart"
        } else {
            "$bookName $chapter:$verseStart-$verseEnd"
        }
        return SavedVerse(
            folderId = folderId,
            verseId = verseId,
            reference = reference,
            text = text,
            note = note,
            savedAt = savedAt,
            bookNumber = bookNumber,
            chapter = chapter,
            verseStart = verseStart,
        )
    }
}

package com.obey.app.data.verse

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.obey.app.verse.CorpusVerse
import com.obey.app.verse.VersePool
import com.obey.app.verse.VerseShown
import com.obey.app.verse.VerseSurface

/**
 * The curated corpus, seeded once from assets/verses/corpus.json.
 *
 * Tags are stored comma-separated rather than in a join table: they are a small
 * fixed vocabulary, always read whole, and never queried relationally.
 */
@Entity(tableName = "verse_corpus")
data class VerseCorpusEntity(
    @PrimaryKey val verseId: String,
    val book: String,
    val bookNumber: Int,
    val chapter: Int,
    val verseStart: Int,
    val verseEnd: Int,
    val pool: String,
    val tags: String,
    val weight: Double,
) {
    fun toCorpusVerse(): CorpusVerse = CorpusVerse(
        verseId = verseId,
        book = book,
        bookNumber = bookNumber,
        chapter = chapter,
        verseStart = verseStart,
        verseEnd = verseEnd,
        pool = VersePool.valueOf(pool),
        tags = if (tags.isBlank()) emptyList() else tags.split(","),
        weight = weight,
    )

    companion object {
        fun from(verse: CorpusVerse) = VerseCorpusEntity(
            verseId = verse.verseId,
            book = verse.book,
            bookNumber = verse.bookNumber,
            chapter = verse.chapter,
            verseStart = verse.verseStart,
            verseEnd = verse.verseEnd,
            pool = verse.pool.name,
            tags = verse.tags.joinToString(","),
            weight = verse.weight,
        )
    }
}

@Entity(
    tableName = "verse_history",
    indices = [Index("verseId"), Index("shownAt")],
)
data class VerseHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val verseId: String,
    val shownAt: Long,
    val surface: String,
) {
    fun toVerseShown() = VerseShown(verseId, shownAt, VerseSurface.valueOf(surface))
}

@Dao
interface VerseDao {

    @Upsert
    suspend fun upsertCorpus(verses: List<VerseCorpusEntity>)

    @Query("SELECT * FROM verse_corpus")
    suspend fun corpus(): List<VerseCorpusEntity>

    @Query("SELECT COUNT(*) FROM verse_corpus")
    suspend fun corpusSize(): Int

    @Query("SELECT * FROM verse_history WHERE shownAt >= :since")
    suspend fun historySince(since: Long): List<VerseHistoryEntity>

    @Query("SELECT * FROM verse_history WHERE surface = :surface ORDER BY shownAt DESC LIMIT 1")
    suspend fun mostRecentFor(surface: String): VerseHistoryEntity?

    @Query("INSERT INTO verse_history(verseId, shownAt, surface) VALUES (:verseId, :shownAt, :surface)")
    suspend fun recordShown(verseId: String, shownAt: Long, surface: String)

    /** History older than the longest cooldown can never affect selection. */
    @Query("DELETE FROM verse_history WHERE shownAt < :before")
    suspend fun pruneHistoryBefore(before: Long)
}

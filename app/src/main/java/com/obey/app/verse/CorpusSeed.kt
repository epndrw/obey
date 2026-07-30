package com.obey.app.verse

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** On-disk shape of assets/verses/corpus.json, produced by tools/build_verse_corpus.py. */
@Serializable
data class CorpusSeed(
    val version: Int,
    val verses: List<CorpusSeedVerse>,
)

@Serializable
data class CorpusSeedVerse(
    @SerialName("verse_id") val verseId: String,
    val book: String,
    @SerialName("book_number") val bookNumber: Int,
    val chapter: Int,
    @SerialName("verse_start") val verseStart: Int,
    @SerialName("verse_end") val verseEnd: Int,
    val pool: String,
    val tags: List<String>,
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
        tags = tags,
        weight = weight,
    )
}

object CorpusParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String): List<CorpusVerse> =
        json.decodeFromString<CorpusSeed>(raw).verses.map { it.toCorpusVerse() }
}

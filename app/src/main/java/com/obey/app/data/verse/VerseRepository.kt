package com.obey.app.data.verse

import android.content.Context
import android.util.Log
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.verse.CorpusParser
import com.obey.app.verse.CorpusVerse
import com.obey.app.verse.VerseSelection
import com.obey.app.verse.VerseSelector
import com.obey.app.verse.VerseSettings
import com.obey.app.verse.VerseSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A verse ready to render. */
data class DisplayVerse(
    val verseId: String,
    val reference: String,
    val text: String,
)

/**
 * Owns the verse lifecycle: import, seed, select, record.
 *
 * Selection is deterministic per rotation bucket, so this also guards against
 * writing a history row on every recomposition -- only a genuinely new bucket
 * records a showing.
 */
class VerseRepository(
    private val context: Context,
    private val dao: VerseDao,
    private val settings: SettingsRepository,
    private val bible: BibleTextSource = BibleTextSource(context),
) {

    private val seedMutex = Mutex()
    private var selector: VerseSelector? = null

    /** Copies the Bible across and seeds the corpus. Idempotent. */
    suspend fun initialise() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            bible.ensureImported()
            if (dao.corpusSize() == 0) seedCorpus()
        }
    }

    private suspend fun seedCorpus() {
        val raw = runCatching {
            context.assets.open(CORPUS_ASSET).bufferedReader().use { it.readText() }
        }.getOrElse {
            Log.e(TAG, "corpus asset unreadable", it)
            return
        }

        val verses = runCatching { CorpusParser.parse(raw) }.getOrElse {
            Log.e(TAG, "corpus asset malformed", it)
            return
        }

        dao.upsertCorpus(verses.map(VerseCorpusEntity::from))
        Log.i(TAG, "seeded ${verses.size} corpus verses")
    }

    private suspend fun selector(): VerseSelector {
        selector?.let { return it }
        val corpus = dao.corpus().map { it.toCorpusVerse() }
        return VerseSelector(corpus).also { selector = it }
    }

    /**
     * The verse for the current rotation bucket on [surface].
     *
     * Records a showing only when the bucket has actually advanced, so
     * re-reading within a bucket is free and doesn't pollute history.
     */
    suspend fun currentVerse(
        surface: VerseSurface,
        nowMillis: Long = System.currentTimeMillis(),
    ): DisplayVerse? = withContext(Dispatchers.IO) {
        initialise()

        val verseSettings = settings.verseSettings.first()
        val engine = selector()

        val history = dao
            .historySince(nowMillis - HISTORY_RETENTION_DAYS * MILLIS_PER_DAY)
            .map { it.toVerseShown() }

        val selection = engine.select(nowMillis, surface, verseSettings, history)
            ?: return@withContext null

        if (selection.relaxation == VerseSelection.Relaxation.COOLDOWN_NONE) {
            Log.w(TAG, "corpus exhausted; cooldown dropped for ${selection.verse.verseId}")
        }

        recordIfNewBucket(selection, surface, nowMillis, verseSettings, engine)
        render(selection.verse)
    }

    private suspend fun recordIfNewBucket(
        selection: VerseSelection,
        surface: VerseSurface,
        nowMillis: Long,
        verseSettings: VerseSettings,
        engine: VerseSelector,
    ) {
        val currentBucket = engine.bucketOrdinal(nowMillis, verseSettings.rotation)
        val previous = dao.mostRecentFor(surface.name)
        val previousBucket = previous?.let {
            engine.bucketOrdinal(it.shownAt, verseSettings.rotation)
        }

        if (previous != null &&
            previousBucket == currentBucket &&
            previous.verseId == selection.verse.verseId
        ) {
            return
        }

        dao.recordShown(selection.verse.verseId, nowMillis, surface.name)
        dao.pruneHistoryBefore(nowMillis - HISTORY_RETENTION_DAYS * MILLIS_PER_DAY)
    }

    private fun render(verse: CorpusVerse): DisplayVerse? {
        val text = bible.textFor(
            verse.bookNumber, verse.chapter, verse.verseStart, verse.verseEnd,
        ) ?: return null
        val bookName = bible.bookName(verse.bookNumber) ?: verse.book
        return DisplayVerse(
            verseId = verse.verseId,
            reference = verse.reference(bookName),
            text = text,
        )
    }

    /** Settings changed: rebuild the selector so new weights apply next bucket. */
    fun invalidate() {
        selector = null
    }

    private companion object {
        const val CORPUS_ASSET = "verses/corpus.json"
        const val TAG = "VerseRepository"

        /** Longest cooldown is 21 days; keep a little more than that. */
        const val HISTORY_RETENTION_DAYS = 30L
        const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}

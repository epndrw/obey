package com.obey.app.data.verse

import android.content.Context
import android.util.Log
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.data.theme.SavedVerseEntity
import com.obey.app.data.theme.ThemeDao
import com.obey.app.verse.CorpusParser
import com.obey.app.verse.VersePool
import com.obey.app.verse.VerseSelection
import com.obey.app.verse.VerseSelector
import com.obey.app.verse.VerseSettings
import com.obey.app.verse.VerseSurface
import com.obey.app.verse.VerseTrimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A verse ready to render.
 *
 * Carries [pool] and [tag] so "Why this verse?" can show the actual reason it
 * was chosen. That transparency is the point: it proves the selection is real
 * rather than a shuffle.
 */
data class DisplayVerse(
    val verseId: String,
    val reference: String,
    /** Trimmed for the home screen. */
    val text: String,
    /** Untrimmed, for sharing and the notification, where there is room. */
    val fullText: String,
    val pool: VersePool,
    val tag: String?,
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
    private val themeDao: ThemeDao,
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
        val currentBucket = engine.bucketOrdinal(nowMillis, verseSettings.rotation)

        // Inside the same bucket, RE-SHOW what was already shown rather than
        // selecting again.
        //
        // Selecting again is actively destructive: the cooldown filter excludes
        // the verse we just recorded, so it returns a different one, records
        // that too, and every glance at the home screen burns another verse out
        // of the 14-day pool. Determinism from the seeded RNG is not enough on
        // its own, because the history it filters against has changed.
        val previous = dao.mostRecentFor(surface.name)
        if (previous != null &&
            engine.bucketOrdinal(previous.shownAt, verseSettings.rotation) == currentBucket
        ) {
            reShow(previous.verseId)?.let { return@withContext it }
        }

        val history = dao
            .historySince(nowMillis - HISTORY_RETENTION_DAYS * MILLIS_PER_DAY)
            .map { it.toVerseShown() }

        val selection = engine.select(nowMillis, surface, verseSettings, history)
            ?: return@withContext null

        if (selection.relaxation == VerseSelection.Relaxation.COOLDOWN_NONE) {
            Log.w(TAG, "corpus exhausted; cooldown dropped for ${selection.verse.verseId}")
        }

        dao.recordShown(selection.verse.verseId, nowMillis, surface.name)
        dao.pruneHistoryBefore(nowMillis - HISTORY_RETENTION_DAYS * MILLIS_PER_DAY)
        render(selection, settings.translation.first())
    }

    /** Rebuild a DisplayVerse for an already-recorded verse, without selecting. */
    private suspend fun reShow(verseId: String): DisplayVerse? {
        val entity = dao.corpus().firstOrNull { it.verseId == verseId } ?: return null
        val verse = entity.toCorpusVerse()
        val tags = settings.verseSettings.first().struggleTags
        return render(
            VerseSelection(
                verse = verse,
                pool = verse.pool,
                tag = verse.tags.firstOrNull { it in tags },
                relaxation = VerseSelection.Relaxation.NONE,
            ),
            settings.translation.first(),
        )
    }

    /**
     * Skip the current verse and pick another.
     *
     * Records the current one as shown first, so the cooldown filter naturally
     * excludes it from the replacement without needing a special case.
     */
    suspend fun nextVerse(
        surface: VerseSurface,
        nowMillis: Long = System.currentTimeMillis(),
    ): DisplayVerse? = withContext(Dispatchers.IO) {
        val verseSettings = settings.verseSettings.first()
        val engine = selector()

        val history = dao
            .historySince(nowMillis - HISTORY_RETENTION_DAYS * MILLIS_PER_DAY)
            .map { it.toVerseShown() }

        // Nudge the clock into the next bucket so the deterministic seed differs;
        // otherwise the same bucket would deterministically return the same verse.
        val nudged = nowMillis + verseSettings.rotation.hours * MILLIS_PER_HOUR
        val selection = engine.select(nudged, surface, verseSettings, history)
            ?: return@withContext null

        dao.recordShown(selection.verse.verseId, nowMillis, surface.name)
        render(selection, settings.translation.first())
    }

    /**
     * @param translation which Bible to read the words out of. Passing this is
     *   the whole reason a downloaded language changes the daily verse: the
     *   corpus stores only a reference, so the text and the book name in the
     *   reference both come from whichever Bible file is active. Omitting it
     *   silently fell back to English and left the home screen in English no
     *   matter which language was installed.
     */
    private fun render(selection: VerseSelection, translation: String): DisplayVerse? {
        val verse = selection.verse
        val text = bible.textFor(
            verse.bookNumber, verse.chapter, verse.verseStart, verse.verseEnd, translation,
        ) ?: return null
        val bookName = bible.bookName(verse.bookNumber, translation) ?: verse.book
        return DisplayVerse(
            verseId = verse.verseId,
            reference = verse.reference(bookName),
            // Trimmed at a sentence or clause boundary rather than left to
            // maxLines, which strands half-words like "...who enro...".
            text = VerseTrimmer.trim(text),
            fullText = text,
            pool = selection.pool,
            tag = selection.tag,
        )
    }

    suspend fun setSaved(verseId: String, saved: Boolean) = withContext(Dispatchers.IO) {
        if (saved) themeDao.saveVerse(SavedVerseEntity(verseId, System.currentTimeMillis()))
        else themeDao.unsaveVerse(verseId)
    }

    suspend fun isSaved(verseId: String): Boolean =
        withContext(Dispatchers.IO) { themeDao.isSaved(verseId) }

    /** Resolve a corpus verse id back to a concrete reference for deep links. */
    suspend fun referenceOf(verseId: String): VerseRef? = withContext(Dispatchers.IO) {
        dao.corpus().firstOrNull { it.verseId == verseId }?.let {
            VerseRef(it.bookNumber, it.chapter, it.verseStart)
        }
    }

    /**
     * Nightly housekeeping: pick up any corpus additions shipped in an update,
     * and drop history too old to affect the longest cooldown.
     */
    suspend fun runMaintenance() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            if (dao.corpusSize() == 0) seedCorpus()
        }
        dao.pruneHistoryBefore(System.currentTimeMillis() - HISTORY_RETENTION_DAYS * MILLIS_PER_DAY)
        selector = null
    }

    /** Wipe the shown-history, so every verse becomes eligible again. */
    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.pruneHistoryBefore(System.currentTimeMillis())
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
        const val MILLIS_PER_HOUR = 60L * 60L * 1000L
        const val MILLIS_PER_DAY = 24L * MILLIS_PER_HOUR
    }
}

package com.obey.app.reader

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.obey.app.data.AppContainer
import com.obey.app.data.reader.ChapterContent
import com.obey.app.data.reader.ReaderRepository
import com.obey.app.data.reader.ReadingTimer
import com.obey.app.data.limits.BypassReason
import com.obey.app.data.limits.LimitsRepository
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.limits.ReadToContinue
import com.obey.app.data.verse.BibleBook
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ReaderViewModel(
    private val readerRepository: ReaderRepository,
    private val settingsRepository: SettingsRepository,
    private val limitsRepository: LimitsRepository,
) : ViewModel() {

    /** Set when a read-to-continue challenge is satisfied, so the UI can say so. */
    private val _readingChallengeCompleted = MutableStateFlow(false)
    val readingChallengeCompleted: StateFlow<Boolean> =
        _readingChallengeCompleted.asStateFlow()

    /** Live remaining seconds of any active challenge, for the reader banner. */
    val challenge: StateFlow<ReadToContinue.Challenge?> = MutableStateFlow(ReadToContinue.active)

    private val _chapter = MutableStateFlow<ChapterContent?>(null)
    val chapter: StateFlow<ChapterContent?> = _chapter.asStateFlow()

    /** The verse to highlight and scroll to, if we arrived from a tap. */
    private val _focusedVerse = MutableStateFlow<Int?>(null)
    val focusedVerse: StateFlow<Int?> = _focusedVerse.asStateFlow()

    private val _books = MutableStateFlow<List<BibleBook>>(emptyList())
    val books: StateFlow<List<BibleBook>> = _books.asStateFlow()

    private val _translations = MutableStateFlow<List<String>>(emptyList())
    val translations: StateFlow<List<String>> = _translations.asStateFlow()

    val translation: StateFlow<String> = settingsRepository.translation
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.DEFAULT_TRANSLATION)

    val textScale: StateFlow<Float> = settingsRepository.readerTextScale
        .stateIn(viewModelScope, SharingStarted.Eagerly, 1.0f)

    private val _savedVerseIds = MutableStateFlow<Set<String>>(emptySet())
    val savedVerseIds: StateFlow<Set<String>> = _savedVerseIds.asStateFlow()

    /**
     * Monotonic clock, so a system time change can't fabricate or erase reading
     * time. Flushed periodically as well as on pause.
     */
    private val timer = ReadingTimer(
        monotonicMillis = { SystemClock.elapsedRealtime() },
        persist = { seconds ->
            readerRepository.addReadingSeconds(seconds)
            // Feed the same lifecycle-driven seconds to any read-to-continue
            // challenge. Routing through here is what guarantees only genuine
            // foreground reading counts: the timer is already stopped on pause.
            ReadToContinue.credit(seconds)?.let { completed ->
                limitsRepository.grantBypass(
                    packageName = completed.packageName,
                    durationMillis = ReadToContinue.GRANT_MILLIS,
                    reason = BypassReason.READ,
                )
                ReadToContinue.clear()
                _readingChallengeCompleted.value = true
            }
        },
    )
    private var flushJob: Job? = null

    /** Today's accumulated reading time; Prompt 5 will gate blocked apps on this. */
    val readingSecondsToday: StateFlow<Long> =
        readerRepository.observeReadingSecondsToday()
            .map { it ?: 0L }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    init {
        viewModelScope.launch {
            _translations.value = readerRepository.translations()
            _books.value = readerRepository.books(activeTranslation())
        }
    }

    /**
     * The chosen translation, read so it is actually settled.
     *
     * NOT [translation].first(): that is a StateFlow seeded with
     * DEFAULT_TRANSLATION, and first() returns whatever it holds right now —
     * which at reader startup is still "WEB", because DataStore has not emitted
     * the real value yet. ReaderActivity calls open() in onCreate, so reading
     * the StateFlow there opened every chapter in English no matter the
     * language. The cold DataStore flow's first() genuinely suspends until the
     * stored value arrives.
     */
    private suspend fun activeTranslation(): String = settingsRepository.translation.first()

    fun open(bookNumber: Int, chapterNumber: Int, verse: Int?) = viewModelScope.launch {
        val code = activeTranslation()
        val content = readerRepository.chapter(bookNumber, chapterNumber, code) ?: return@launch
        _chapter.value = content
        _focusedVerse.value = verse
        refreshSaved()
        readerRepository.saveProgress(bookNumber, chapterNumber, verse ?: 1)
    }

    /** Resume wherever the user last was, or Genesis 1 on a first run. */
    fun openLastOrDefault() = viewModelScope.launch {
        val progress = readerRepository.mostRecentProgress()
        open(progress?.bookNumber ?: 1, progress?.chapter ?: 1, progress?.verse)
    }

    fun nextChapter() = viewModelScope.launch {
        val current = _chapter.value ?: return@launch
        val (book, chapterNumber) = when {
            current.chapter < current.chapterCount -> current.bookNumber to current.chapter + 1
            // Book boundary: roll into the next book's first chapter, and stop
            // at Revelation rather than wrapping to Genesis.
            current.bookNumber < LAST_BOOK -> current.bookNumber + 1 to 1
            else -> return@launch
        }
        openSilently(book, chapterNumber)
    }

    fun previousChapter() = viewModelScope.launch {
        val current = _chapter.value ?: return@launch
        val (book, chapterNumber) = when {
            current.chapter > 1 -> current.bookNumber to current.chapter - 1
            // Book boundary: land on the LAST chapter of the previous book, and
            // stop at Genesis rather than wrapping round to Revelation.
            current.bookNumber > FIRST_BOOK -> {
                val previousBook = current.bookNumber - 1
                previousBook to chapterCountOf(previousBook)
            }
            else -> return@launch
        }
        openSilently(book, chapterNumber)
    }

    private fun chapterCountOf(bookNumber: Int): Int =
        _books.value.firstOrNull { it.number == bookNumber }?.chapterCount ?: 1

    private suspend fun openSilently(bookNumber: Int, chapterNumber: Int) {
        val code = activeTranslation()
        val content = readerRepository.chapter(bookNumber, chapterNumber, code) ?: return
        _chapter.value = content
        _focusedVerse.value = null
        readerRepository.saveProgress(bookNumber, chapterNumber, 1)
    }

    fun setTranslation(code: String) = viewModelScope.launch {
        settingsRepository.setTranslation(code)
        val current = _chapter.value ?: return@launch
        _books.value = readerRepository.books(code)
        _chapter.value = readerRepository.chapter(current.bookNumber, current.chapter, code)
    }

    fun setTextScale(scale: Float) = viewModelScope.launch {
        settingsRepository.setReaderTextScale(scale)
    }

    // ---- verse actions -----------------------------------------------------

    fun verseIdFor(bookNumber: Int, chapter: Int, verse: Int): String =
        "${bookOsis(bookNumber)}.$chapter.$verse"

    fun toggleSave(bookNumber: Int, chapter: Int, verse: Int) = viewModelScope.launch {
        val id = verseIdFor(bookNumber, chapter, verse)
        if (id in _savedVerseIds.value) {
            readerRepository.unsave(id)
        } else {
            readerRepository.save(id, bookNumber, chapter, verse, verse)
        }
        refreshSaved()
    }

    private suspend fun refreshSaved() {
        _savedVerseIds.value = readerRepository
            .savedVerses(activeTranslation())
            .map { it.verseId }
            .toSet()
    }

    // ---- timer -------------------------------------------------------------

    fun onScreenVisible() {
        timer.start()
        flushJob?.cancel()
        flushJob = viewModelScope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MILLIS)
                timer.flush()
            }
        }
    }

    fun onScreenHidden() {
        flushJob?.cancel()
        flushJob = null
        viewModelScope.launch { timer.stop() }
    }

    override fun onCleared() {
        flushJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val FIRST_BOOK = 1
        private const val LAST_BOOK = 66
        private const val FLUSH_INTERVAL_MILLIS = 30_000L

        /** Mirrors the corpus verse-id scheme so saves interoperate. */
        private val OSIS = listOf(
            "Gen", "Exod", "Lev", "Num", "Deut", "Josh", "Judg", "Ruth", "1Sam",
            "2Sam", "1Kgs", "2Kgs", "1Chr", "2Chr", "Ezra", "Neh", "Esth", "Job",
            "Ps", "Prov", "Eccl", "Song", "Isa", "Jer", "Lam", "Ezek", "Dan",
            "Hos", "Joel", "Amos", "Obad", "Jonah", "Mic", "Nah", "Hab", "Zeph",
            "Hag", "Zech", "Mal", "Matt", "Mark", "Luke", "John", "Acts", "Rom",
            "1Cor", "2Cor", "Gal", "Eph", "Phil", "Col", "1Thess", "2Thess",
            "1Tim", "2Tim", "Titus", "Phlm", "Heb", "Jas", "1Pet", "2Pet",
            "1John", "2John", "3John", "Jude", "Rev",
        )

        fun bookOsis(bookNumber: Int): String =
            OSIS.getOrElse(bookNumber - 1) { "Bk$bookNumber" }

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ReaderViewModel(
                    container.readerRepository,
                    container.settingsRepository,
                    container.limitsRepository,
                )
            }
        }
    }
}

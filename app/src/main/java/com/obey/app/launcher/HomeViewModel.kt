package com.obey.app.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.obey.app.data.AppContainer
import com.obey.app.data.apps.AppItem
import com.obey.app.data.apps.AppRepository
import com.obey.app.data.limits.FocusSettings
import com.obey.app.data.limits.LimitStatus
import com.obey.app.data.language.LanguagePack
import com.obey.app.data.language.LanguageRepository
import com.obey.app.data.language.LanguageRow
import com.obey.app.data.limits.LimitsRepository
import com.obey.app.data.reader.ReaderRepository
import com.obey.app.data.reader.SavedVerse
import com.obey.app.data.reader.VerseFolder
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.data.theme.BackgroundCatalog
import com.obey.app.data.verse.DisplayVerse
import com.obey.app.data.verse.VerseRepository
import com.obey.app.data.weather.Temperature
import com.obey.app.data.weather.WeatherProvider
import com.obey.app.launcher.search.AppMatcher
import com.obey.app.theme.BackgroundMode
import com.obey.app.theme.BackgroundSource
import com.obey.app.theme.ThemeFamily
import com.obey.app.theme.legibility.BackgroundAnalyzer
import com.obey.app.theme.legibility.LegibilityPlan
import com.obey.app.theme.legibility.TextTone
import com.obey.app.verse.CooldownWindow
import com.obey.app.verse.PoolWeights
import com.obey.app.verse.RotationInterval
import com.obey.app.verse.VerseSettings
import com.obey.app.verse.VerseSurface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/** What the home surface is currently showing. */
sealed interface HomeMode {
    data object Idle : HomeMode
    data object Search : HomeMode
    data object Drawer : HomeMode
    data object Settings : HomeMode
    data object VersePriorities : HomeMode
    data object Appearance : HomeMode
    data object SavedVerses : HomeMode
    data object Notifications : HomeMode
    data object Focus : HomeMode
    data object Permissions : HomeMode
    data object OffRamp : HomeMode
    data object Data : HomeMode
    data object About : HomeMode
    /** Picking an app for a specific home slot. */
    data class SlotPicker(val slotIndex: Int) : HomeMode
    data object Blocking : HomeMode
    data object Clock : HomeMode
    data object Community : HomeMode
    data object Language : HomeMode
}

class HomeViewModel(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
    private val verseRepository: VerseRepository,
    private val limitsRepository: LimitsRepository,
    private val readerRepository: ReaderRepository,
    private val languageRepository: LanguageRepository,
    private val backgroundCatalog: BackgroundCatalog,
    private val backgroundAnalyzer: BackgroundAnalyzer,
    weatherProvider: WeatherProvider,
) : ViewModel() {

    private val _mode = MutableStateFlow<HomeMode>(HomeMode.Idle)
    val mode: StateFlow<HomeMode> = _mode.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** The app whose action sheet is open, if any. */
    private val _sheetTarget = MutableStateFlow<AppItem?>(null)
    val sheetTarget: StateFlow<AppItem?> = _sheetTarget.asStateFlow()

    private val _transientMessage = MutableStateFlow<Int?>(null)
    val transientMessage: StateFlow<Int?> = _transientMessage.asStateFlow()

    val favourites: StateFlow<List<AppItem>> =
        appRepository.favourites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allApps: StateFlow<List<AppItem>> =
        appRepository.visibleApps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchResults: StateFlow<List<AppItem>> =
        combine(allApps, _query) { apps, query ->
            if (query.isBlank()) apps
            else AppMatcher.rank(
                candidates = apps,
                query = query,
                labelOf = { it.displayLabel },
                launchCountOf = { it.launchCount },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ticks on each minute boundary rather than every second: nothing shows seconds. */
    val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            val current = LocalDateTime.now()
            emit(current)
            delay(millisUntilNextMinute(current))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalDateTime.now())

    /** Null in v1 — there is no weather source yet, so the UI hides the slot. */
    val temperature: StateFlow<Temperature?> = flow {
        emit(weatherProvider.currentTemperature())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val autoLaunchSingleResult: StateFlow<Boolean> = settingsRepository.autoLaunchSingleResult
        // Matches the stored default, so the first frame does not behave as off.
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val doubleTapToLock: StateFlow<Boolean> = settingsRepository.doubleTapToLock
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val onboardingComplete: StateFlow<Boolean?> = settingsRepository.onboardingComplete
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val verseSettings: StateFlow<VerseSettings> = settingsRepository.verseSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, VerseSettings())

    val rawWeights: StateFlow<PoolWeights> = settingsRepository.rawWeights
        .stateIn(viewModelScope, SharingStarted.Eagerly, PoolWeights())

    private val _verse = MutableStateFlow<DisplayVerse?>(null)
    val verse: StateFlow<DisplayVerse?> = _verse.asStateFlow()

    // ---- visual layer ------------------------------------------------------

    val grayscale: StateFlow<Boolean> = settingsRepository.grayscale
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val shareWordmark: StateFlow<Boolean> = settingsRepository.shareWordmark
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val themeFamily: StateFlow<ThemeFamily> = settingsRepository.themeFamily
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeFamily.DEFAULT)

    val backgroundMode: StateFlow<BackgroundMode> = settingsRepository.backgroundMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, BackgroundMode.DEFAULT)

    val fixedSlug: StateFlow<String?> = settingsRepository.fixedBackgroundSlug
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _background = MutableStateFlow<BackgroundSource>(BackgroundSource.Pure)
    val background: StateFlow<BackgroundSource> = _background.asStateFlow()

    private val _legibility = MutableStateFlow(LegibilityPlan.FOR_PURE)
    val legibility: StateFlow<LegibilityPlan> = _legibility.asStateFlow()

    private val _sheetVerse = MutableStateFlow<DisplayVerse?>(null)
    val sheetVerse: StateFlow<DisplayVerse?> = _sheetVerse.asStateFlow()

    private val _sheetVerseSaved = MutableStateFlow(false)
    val sheetVerseSaved: StateFlow<Boolean> = _sheetVerseSaved.asStateFlow()

    /** Screen width in px, needed to pick the 1080 vs 1440 asset. */
    private var screenWidthPx = 1080

    fun availableBackgrounds(family: ThemeFamily): List<String> =
        backgroundCatalog.slugs(family)

    init {
        // Recompute whenever the rotation bucket ticks over. `now` already emits
        // on minute boundaries, so this costs nothing extra.
        viewModelScope.launch {
            // Translation is an input here, not just a setting: installing a
            // language must redraw the verse in it straight away rather than
            // waiting for the next rotation, which could be an hour off.
            combine(
                now,
                settingsRepository.verseSettings,
                settingsRepository.translation,
            ) { instant, _, _ -> instant }
                .collect { instant ->
                    val millis =
                        instant.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    _verse.value = verseRepository.currentVerse(VerseSurface.HOME, millis)
                }
        }

        // Background + legibility are recomputed only when the inputs change,
        // never during composition. The analyzer caches to Room, so after the
        // first run per image this is a single indexed read.
        viewModelScope.launch {
            combine(
                settingsRepository.themeFamily,
                settingsRepository.backgroundMode,
                settingsRepository.fixedBackgroundSlug,
                now,
            ) { family, mode, slug, instant ->
                backgroundCatalog.backgroundFor(
                    family = family,
                    mode = mode,
                    fixedSlug = slug,
                    screenWidth = screenWidthPx,
                    date = instant.toLocalDate(),
                )
            }
                .distinctUntilChanged()
                .collect { source ->
                    _background.value = source
                    _legibility.value = backgroundAnalyzer.planFor(source)
                }
        }
    }

    fun onScreenWidthChanged(widthPx: Int) {
        screenWidthPx = widthPx
    }

    // ---- navigation --------------------------------------------------------

    fun openSearch() {
        _query.value = ""
        _mode.value = HomeMode.Search
    }

    fun openDrawer() {
        _mode.value = HomeMode.Drawer
    }

    fun openSettings() {
        _mode.value = HomeMode.Settings
    }

    fun openVersePriorities() {
        _mode.value = HomeMode.VersePriorities
    }

    fun openAppearance() {
        _mode.value = HomeMode.Appearance
    }

    fun openSavedVerses() {
        _mode.value = HomeMode.SavedVerses
        refreshSaved()
    }

    fun openNotificationSettings() {
        _mode.value = HomeMode.Notifications
    }

    fun openFocus() {
        _mode.value = HomeMode.Focus
        refreshLimits()
    }

    fun openPermissions() {
        _mode.value = HomeMode.Permissions
    }

    fun openOffRamp() {
        _mode.value = HomeMode.OffRamp
    }

    fun openData() {
        _mode.value = HomeMode.Data
    }

    fun openAbout() {
        _mode.value = HomeMode.About
    }

    fun openBlocking() {
        _mode.value = HomeMode.Blocking
        refreshLimits()
    }

    // ---- home slots --------------------------------------------------------

    /**
     * Exactly six positions, in order. A gap stays a gap: the slot index is the
     * stored favouriteOrder, so filling slot 4 never shifts slots 0-3.
     */
    val slots: StateFlow<List<AppItem?>> = favourites
        .map(::slotsFrom)
        .stateIn(viewModelScope, SharingStarted.Eagerly, List(APP_SLOT_COUNT) { null })

    fun openClock() { _mode.value = HomeMode.Clock }

    fun openLanguage() { _mode.value = HomeMode.Language }

    fun openCommunity() { _mode.value = HomeMode.Community }

    /**
     * Replace the app occupying a home slot.
     *
     * Reuses the empty-slot picker, targeted at the slot this app already sits
     * in, so choosing a replacement drops it straight into the same position.
     */
    fun changeSlotOf(app: AppItem) {
        _sheetTarget.value = null
        openSlotPicker(app.favouriteOrder)
    }

    fun openSlotPicker(slotIndex: Int) {
        _query.value = ""
        _mode.value = HomeMode.SlotPicker(slotIndex)
    }

    /** Assign the chosen app to the slot the picker was opened for. */
    fun assignToSlot(slotIndex: Int, app: AppItem) = viewModelScope.launch {
        appRepository.assignSlot(app.componentKey, slotIndex)
        returnToIdle()
    }

    // ---- home widget toggles ----------------------------------------------

    val showCalendar: StateFlow<Boolean> = settingsRepository.showCalendar
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val showBattery: StateFlow<Boolean> = settingsRepository.showBattery
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val use24HourClock: StateFlow<Boolean> = settingsRepository.use24HourClock
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setShowCalendar(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setShowCalendar(enabled)
    }

    fun setShowBattery(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setShowBattery(enabled)
    }

    fun setUse24HourClock(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setUse24HourClock(enabled)
    }

    // ---- language ----------------------------------------------------------

    val languageRows: StateFlow<List<LanguageRow>> = languageRepository.rows
        .onEach {
            // Rows re-emit when a download finishes, which is the moment the
            // Bible can start being read in the new language.
            languageRepository.syncTranslation()
            _storageUsed.value = languageRepository.downloadedBytes()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _storageUsed = MutableStateFlow(0L)
    val storageUsed: StateFlow<Long> = _storageUsed.asStateFlow()

    fun refreshStorageUsed() = viewModelScope.launch {
        _storageUsed.value = languageRepository.downloadedBytes()
    }

    /**
     * Switch language. The caller supplies [onRelaunch] because changing the
     * interface language means recreating the Activity, which only it can do.
     */
    fun selectLanguage(pack: LanguagePack, onRelaunch: () -> Unit) = viewModelScope.launch {
        // The interface can switch immediately because its strings are bundled;
        // the Bible is 8 MB and follows when it arrives.
        languageRepository.activate(pack)
        languageRepository.download(pack)
        onRelaunch()
    }

    fun deleteLanguage(pack: LanguagePack) = viewModelScope.launch {
        languageRepository.delete(pack)
        _storageUsed.value = languageRepository.downloadedBytes()
    }

    // ---- verse save / share -----------------------------------------------

    fun showVerseSheet(verse: DisplayVerse) = viewModelScope.launch {
        _sheetVerseSaved.value = verseRepository.isSaved(verse.verseId)
        _sheetVerse.value = verse
    }

    /** Long-press save: persists with the reference, so Saved can resolve it. */
    fun toggleSaveCurrentVerse() = viewModelScope.launch {
        val verse = _sheetVerse.value ?: return@launch
        val reference = verseRepository.referenceOf(verse.verseId)
        if (_sheetVerseSaved.value) {
            readerRepository.unsave(verse.verseId)
        } else if (reference != null) {
            readerRepository.save(
                verseId = verse.verseId,
                bookNumber = reference.bookNumber,
                chapter = reference.chapter,
                verseStart = reference.verse,
                verseEnd = reference.verse,
            )
        }
        _sheetVerseSaved.value = !_sheetVerseSaved.value
        _sheetVerse.value = null
    }

    /** Saved verses as JSON, for the user to keep somewhere we do not control. */
    fun exportSavedVerses(onReady: (String) -> Unit) = viewModelScope.launch {
        val translation = settingsRepository.translation.first()
        val verses = readerRepository.savedVerses(translation)
        val json = buildString {
            append("{\n  \"translation\": \"").append(translation).append("\",\n  \"verses\": [\n")
            verses.forEachIndexed { index, verse ->
                append("    {\"reference\": ").append(quote(verse.reference))
                append(", \"text\": ").append(quote(verse.text))
                append(", \"note\": ").append(quote(verse.note ?: ""))
                append(", \"savedAt\": ").append(verse.savedAt).append("}")
                if (index != verses.lastIndex) append(",")
                append("\n")
            }
            append("  ]\n}")
        }
        onReady(json)
    }

    private fun quote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

    fun clearVerseHistory() = viewModelScope.launch {
        verseRepository.clearHistory()
        verseRepository.invalidate()
    }

    fun resetOnboarding() = viewModelScope.launch {
        settingsRepository.setOnboardingComplete(false)
        returnToIdle()
    }

    // ---- focus limits ------------------------------------------------------

    private val _limitStatuses = MutableStateFlow<List<LimitStatus>>(emptyList())
    val limitStatuses: StateFlow<List<LimitStatus>> = _limitStatuses.asStateFlow()

    val focusSettings: StateFlow<FocusSettings> = settingsRepository.focusSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, FocusSettings())

    private fun refreshLimits() = viewModelScope.launch {
        _limitStatuses.value = limitsRepository.enabledLimits().mapNotNull {
            limitsRepository.statusFor(it.packageName)
        }
    }

    /**
     * @param onLimitsChanged lets the caller start or stop the monitor service;
     *   the ViewModel has no business touching a Context.
     */
    fun setLimit(
        packageName: String,
        seconds: Int,
        onLimitsChanged: (hasLimits: Boolean) -> Unit,
    ) = viewModelScope.launch {
        limitsRepository.setLimit(packageName, seconds)
        refreshLimits()
        onLimitsChanged(limitsRepository.enabledLimits().isNotEmpty())
    }

    fun removeLimit(
        packageName: String,
        onLimitsChanged: (hasLimits: Boolean) -> Unit,
    ) = viewModelScope.launch {
        limitsRepository.removeLimit(packageName)
        refreshLimits()
        onLimitsChanged(limitsRepository.enabledLimits().isNotEmpty())
    }

    fun setFocusSettings(settings: FocusSettings) = viewModelScope.launch {
        settingsRepository.setFocusReadMinutes(settings.readMinutes)
        settingsRepository.setFocusWaitSeconds(settings.waitSeconds)
        settingsRepository.setFocusAllowRead(settings.allowRead)
        settingsRepository.setFocusAllowWait(settings.allowWait)
    }

    /** Human label for a package, falling back to the package name. */
    fun labelFor(packageName: String): String =
        allApps.value.firstOrNull { it.packageName == packageName }?.displayLabel ?: packageName

    // ---- saved verses ------------------------------------------------------

    private val _savedQuery = MutableStateFlow("")
    val savedQuery: StateFlow<String> = _savedQuery.asStateFlow()

    private val _savedVerses = MutableStateFlow<List<SavedVerse>>(emptyList())

    /** Null means "All": every saved verse, filed or not. */
    private val _selectedFolder = MutableStateFlow<Long?>(null)
    val selectedFolder: StateFlow<Long?> = _selectedFolder.asStateFlow()

    /** The search results, narrowed to the chosen folder. */
    val savedVerses: StateFlow<List<SavedVerse>> =
        combine(_savedVerses, _selectedFolder) { verses, folder ->
            if (folder == null) verses else verses.filter { it.folderId == folder }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onSavedQueryChange(query: String) {
        _savedQuery.value = query
        refreshSaved()
    }

    private fun refreshSaved() = viewModelScope.launch {
        val code = settingsRepository.translation.first()
        _savedVerses.value = readerRepository.searchSaved(_savedQuery.value, code)
    }

    // ---- saved-verse folders ----------------------------------------------

    val folders: StateFlow<List<VerseFolder>> = readerRepository.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectFolder(id: Long?) {
        _selectedFolder.value = id
    }

    fun createFolder(name: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        readerRepository.createFolder(name)
    }

    fun renameFolder(id: Long, name: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        readerRepository.renameFolder(id, name)
    }

    fun deleteFolder(id: Long) = viewModelScope.launch {
        readerRepository.deleteFolder(id)
        // The filter would otherwise point at a folder that no longer exists.
        if (_selectedFolder.value == id) _selectedFolder.value = null
        refreshSaved()
    }

    fun moveToFolder(verse: SavedVerse, folderId: Long?) = viewModelScope.launch {
        readerRepository.moveToFolder(verse.verseId, folderId)
        refreshSaved()
    }

    fun deleteSaved(verse: SavedVerse) = viewModelScope.launch {
        readerRepository.unsave(verse.verseId)
        refreshSaved()
    }

    fun setSavedNote(verse: SavedVerse, note: String) = viewModelScope.launch {
        readerRepository.setNote(verse.verseId, note)
        refreshSaved()
    }

    // ---- notifications -----------------------------------------------------

    val notificationsEnabled: StateFlow<Boolean> = settingsRepository.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val notificationTimes: StateFlow<List<Int>> = settingsRepository.notificationTimes
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Re-arms alarms on every change. The scheduler cancels first, so this is
     * idempotent and cannot leave orphaned alarms for removed times.
     */
    fun setNotificationsEnabled(enabled: Boolean, reschedule: (Boolean, List<Int>) -> Unit) =
        viewModelScope.launch {
            settingsRepository.setNotificationsEnabled(enabled)
            reschedule(enabled, settingsRepository.notificationTimes.first())
        }

    fun setNotificationTimes(times: List<Int>, reschedule: (Boolean, List<Int>) -> Unit) =
        viewModelScope.launch {
            settingsRepository.setNotificationTimes(times)
            val stored = settingsRepository.notificationTimes.first()
            reschedule(settingsRepository.notificationsEnabled.first(), stored)
        }

    fun setShareWordmark(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setShareWordmark(enabled)
    }

    /**
     * Resolve the on-screen verse back to a concrete reference and hand it to
     * the caller to open. The corpus stores a verse id, not a book number, so
     * this lookup is what makes "tap the verse" land in the right chapter.
     */
    fun openReaderFor(
        verse: DisplayVerse,
        open: (book: Int, chapter: Int, verse: Int) -> Unit,
    ) = viewModelScope.launch {
        val reference = verseRepository.referenceOf(verse.verseId) ?: return@launch
        open(reference.bookNumber, reference.chapter, reference.verse)
    }

    // ---- verse actions -----------------------------------------------------

    fun showVerseActions() = viewModelScope.launch {
        val current = _verse.value ?: return@launch
        _sheetVerseSaved.value = verseRepository.isSaved(current.verseId)
        _sheetVerse.value = current
    }

    fun dismissVerseActions() {
        _sheetVerse.value = null
    }

    fun toggleSaveVerse() = viewModelScope.launch {
        val current = _sheetVerse.value ?: return@launch
        val next = !_sheetVerseSaved.value
        verseRepository.setSaved(current.verseId, next)
        _sheetVerseSaved.value = next
    }

    fun nextVerse() = viewModelScope.launch {
        _verse.value = verseRepository.nextVerse(VerseSurface.HOME) ?: _verse.value
        _sheetVerse.value = null
    }

    // ---- appearance --------------------------------------------------------

    fun setThemeFamily(family: ThemeFamily) = viewModelScope.launch {
        settingsRepository.setThemeFamily(family)
    }

    fun setBackgroundMode(mode: BackgroundMode) = viewModelScope.launch {
        settingsRepository.setBackgroundMode(mode)
    }

    fun setFixedBackground(slug: String) = viewModelScope.launch {
        settingsRepository.setFixedBackgroundSlug(slug)
    }

    fun setGrayscale(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setGrayscale(enabled)
    }

    // ---- verse settings ----------------------------------------------------

    fun setWeights(weights: PoolWeights) = viewModelScope.launch {
        settingsRepository.setWeights(weights)
        verseRepository.invalidate()
    }

    fun setStruggleTags(tags: List<String>) = viewModelScope.launch {
        settingsRepository.setStruggleTags(tags)
        verseRepository.invalidate()
    }

    fun setRotation(interval: RotationInterval) = viewModelScope.launch {
        settingsRepository.setRotationHours(interval.hours)
    }

    fun setCooldown(window: CooldownWindow) = viewModelScope.launch {
        settingsRepository.setCooldownDays(window.days)
    }

    fun setPerSurfaceCooldown(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setPerSurfaceCooldown(enabled)
    }

    fun completeOnboarding(struggles: List<String>, themeId: String) = viewModelScope.launch {
        settingsRepository.setStruggleTags(struggles)
        settingsRepository.setThemeId(themeId)
        settingsRepository.setOnboardingComplete(true)
        verseRepository.invalidate()
    }

    /** Back / Escape / a launch all funnel through here. */
    fun returnToIdle() {
        _query.value = ""
        _sheetTarget.value = null
        _mode.value = HomeMode.Idle
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    // ---- app actions -------------------------------------------------------

    fun launch(item: AppItem) {
        appRepository.launch(item)
        returnToIdle()
    }

    fun showActions(item: AppItem) {
        _sheetTarget.value = item
    }

    fun dismissActions() {
        _sheetTarget.value = null
    }

    fun rename(item: AppItem, newLabel: String?) = viewModelScope.launch {
        appRepository.rename(item.componentKey, newLabel)
        dismissActions()
    }

    fun setHidden(item: AppItem, hidden: Boolean) = viewModelScope.launch {
        appRepository.setHidden(item.componentKey, hidden)
        dismissActions()
    }

    fun setFavourite(item: AppItem, favourite: Boolean) = viewModelScope.launch {
        val applied = appRepository.setFavourite(item.componentKey, favourite)
        if (!applied) _transientMessage.value = com.obey.app.R.string.favourites_full
        dismissActions()
    }

    fun openAppInfo(item: AppItem) {
        appRepository.openAppInfo(item)
        dismissActions()
    }

    fun requestUninstall(item: AppItem) {
        appRepository.requestUninstall(item)
        dismissActions()
    }

    fun consumeMessage() {
        _transientMessage.value = null
    }

    fun setDoubleTapToLock(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setDoubleTapToLock(enabled)
    }

    fun setAutoLaunchSingleResult(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setAutoLaunchSingleResult(enabled)
    }

    fun markOnboardingSeen() = viewModelScope.launch {
        settingsRepository.setOnboardingSeen(true)
    }

    private fun millisUntilNextMinute(from: LocalDateTime): Long =
        60_000L - (from.second * 1_000L + from.nano / 1_000_000L)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    appRepository = container.appRepository,
                    settingsRepository = container.settingsRepository,
                    verseRepository = container.verseRepository,
                    limitsRepository = container.limitsRepository,
                    readerRepository = container.readerRepository,
                    languageRepository = container.languageRepository,
                    backgroundCatalog = container.backgroundCatalog,
                    backgroundAnalyzer = container.backgroundAnalyzer,
                    weatherProvider = container.weatherProvider,
                )
            }
        }
    }
}

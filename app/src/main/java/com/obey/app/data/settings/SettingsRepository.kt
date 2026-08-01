package com.obey.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.obey.app.data.limits.FocusSettings
import com.obey.app.theme.BackgroundMode
import com.obey.app.theme.ThemeFamily
import com.obey.app.verse.CooldownWindow
import com.obey.app.verse.PoolWeights
import com.obey.app.verse.RotationInterval
import com.obey.app.verse.VerseSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "obey_settings")

/** User-facing toggles. Deliberately tiny; grows as settings screens land. */
class SettingsRepository(context: Context) {

    private val store = context.applicationContext.dataStore

    /** When exactly one app matches a search, launch it without a tap. */
    /**
     * Open an app the moment it is the only thing left matching.
     *
     * On by default: typing "sp" until only Spotify remains and then having to
     * tap it is a wasted step, and the matcher is strict enough that one result
     * really does mean one intention.
     */
    val autoLaunchSingleResult: Flow<Boolean> =
        store.data.map { it[KEY_AUTO_LAUNCH] ?: true }

    /**
     * Double-tap the home screen to lock the device. OFF by default because it
     * requires device-admin, which is a heavy permission the user must
     * understand before granting.
     */
    val doubleTapToLock: Flow<Boolean> =
        store.data.map { it[KEY_DOUBLE_TAP_LOCK] ?: false }

    /** Whether the "set me as your launcher" explainer has been dismissed. */
    val onboardingSeen: Flow<Boolean> =
        store.data.map { it[KEY_ONBOARDING_SEEN] ?: false }

    /**
     * Whether the default favourites have ever been seeded.
     *
     * Must be an explicit flag, not "are there zero favourites?": a user who
     * deliberately removes every favourite would otherwise get four back on the
     * next app install.
     */
    suspend fun favouritesSeeded(): Boolean =
        store.data.map { it[KEY_FAVOURITES_SEEDED] ?: false }.first()

    suspend fun setFavouritesSeeded(seeded: Boolean) =
        store.edit { it[KEY_FAVOURITES_SEEDED] = seeded }.let {}

    // ---- verse system ------------------------------------------------------

    /** True once the 4-screen onboarding has been completed or skipped. */
    val onboardingComplete: Flow<Boolean> =
        store.data.map { it[KEY_ONBOARDING_COMPLETE] ?: false }

    suspend fun setOnboardingComplete(complete: Boolean) =
        store.edit { it[KEY_ONBOARDING_COMPLETE] = complete }.let {}

    /** Theme id chosen in onboarding; maps onto [ThemeFamily]. */
    val themeId: Flow<String> = store.data.map { it[KEY_THEME] ?: "default" }

    suspend fun setThemeId(id: String) = store.edit { it[KEY_THEME] = id }.let {}

    // ---- visual layer ------------------------------------------------------

    /** PURE by default: the bare design is the strongest look. */
    val themeFamily: Flow<ThemeFamily> =
        store.data.map { ThemeFamily.fromName(it[KEY_THEME_FAMILY]) }

    suspend fun setThemeFamily(family: ThemeFamily) =
        store.edit { it[KEY_THEME_FAMILY] = family.name }.let {}

    val backgroundMode: Flow<BackgroundMode> =
        store.data.map { BackgroundMode.fromName(it[KEY_BACKGROUND_MODE]) }

    suspend fun setBackgroundMode(mode: BackgroundMode) =
        store.edit { it[KEY_BACKGROUND_MODE] = mode.name }.let {}

    /** Which image when [backgroundMode] is FIXED. */
    val fixedBackgroundSlug: Flow<String?> =
        store.data.map { it[KEY_FIXED_BACKGROUND] }

    suspend fun setFixedBackgroundSlug(slug: String?) = store.edit { prefs ->
        if (slug == null) prefs.remove(KEY_FIXED_BACKGROUND) else prefs[KEY_FIXED_BACKGROUND] = slug
    }.let {}

    /** Renders the whole launcher through a saturation-zero colour matrix. */
    val grayscale: Flow<Boolean> = store.data.map { it[KEY_GRAYSCALE] ?: false }

    suspend fun setGrayscale(enabled: Boolean) =
        store.edit { it[KEY_GRAYSCALE] = enabled }.let {}

    // ---- reader ------------------------------------------------------------

    /** Multiplier on the reader's base 18sp. */
    val readerTextScale: Flow<Float> =
        store.data.map { (it[KEY_READER_TEXT_SCALE] ?: 1.0f).coerceIn(0.8f, 1.6f) }

    suspend fun setReaderTextScale(scale: Float) =
        store.edit { it[KEY_READER_TEXT_SCALE] = scale.coerceIn(0.8f, 1.6f) }.let {}

    val translation: Flow<String> =
        store.data.map { it[KEY_TRANSLATION] ?: DEFAULT_TRANSLATION }

    suspend fun setTranslation(code: String) =
        store.edit { it[KEY_TRANSLATION] = code }.let {}

    /** Whether shared images carry the Obey wordmark. */
    val shareWordmark: Flow<Boolean> = store.data.map { it[KEY_SHARE_WORDMARK] ?: true }

    suspend fun setShareWordmark(enabled: Boolean) =
        store.edit { it[KEY_SHARE_WORDMARK] = enabled }.let {}

    // ---- home widgets ------------------------------------------------------

    val showWeather: Flow<Boolean> = store.data.map { it[KEY_SHOW_WEATHER] ?: false }
    val showCalendar: Flow<Boolean> = store.data.map { it[KEY_SHOW_CALENDAR] ?: false }
    val showBattery: Flow<Boolean> = store.data.map { it[KEY_SHOW_BATTERY] ?: true }
    val use24HourClock: Flow<Boolean> = store.data.map { it[KEY_CLOCK_24H] ?: true }

    // ---- language ----------------------------------------------------------

    /**
     * Chosen interface language, or null to follow the phone's own setting.
     *
     * The Bible translation is stored separately rather than derived, because a
     * language can be selected before its pack finishes downloading — the UI
     * switches immediately, the scripture follows when it arrives.
     */
    val languageTag: Flow<String?> = store.data.map { it[KEY_LANGUAGE_TAG] }

    suspend fun setLanguageTag(tag: String) =
        store.edit { it[KEY_LANGUAGE_TAG] = tag }.let {}

    /** One-shot reads, for decisions that must not observe a later change. */
    suspend fun languageTagOnce(): String? = languageTag.first()

    suspend fun translationOnce(): String = translation.first()

    suspend fun setShowWeather(enabled: Boolean) =
        store.edit { it[KEY_SHOW_WEATHER] = enabled }.let {}

    suspend fun setShowCalendar(enabled: Boolean) =
        store.edit { it[KEY_SHOW_CALENDAR] = enabled }.let {}

    suspend fun setShowBattery(enabled: Boolean) =
        store.edit { it[KEY_SHOW_BATTERY] = enabled }.let {}

    suspend fun setUse24HourClock(enabled: Boolean) =
        store.edit { it[KEY_CLOCK_24H] = enabled }.let {}

    // ---- focus -------------------------------------------------------------

    /** One flow so the overlay can never read a half-updated combination. */
    val focusSettings: Flow<FocusSettings> = store.data.map { prefs ->
        FocusSettings(
            readMinutes = prefs[KEY_FOCUS_READ_MINUTES] ?: FocusSettings.DEFAULT_READ_MINUTES,
            waitSeconds = prefs[KEY_FOCUS_WAIT_SECONDS] ?: FocusSettings.DEFAULT_WAIT_SECONDS,
            allowRead = prefs[KEY_FOCUS_ALLOW_READ] ?: true,
            allowWait = prefs[KEY_FOCUS_ALLOW_WAIT] ?: true,
            allowClose = prefs[KEY_FOCUS_ALLOW_CLOSE] ?: true,
        )
    }

    suspend fun setFocusReadMinutes(minutes: Int) =
        store.edit { it[KEY_FOCUS_READ_MINUTES] = minutes }.let {}

    suspend fun setFocusWaitSeconds(seconds: Int) =
        store.edit { it[KEY_FOCUS_WAIT_SECONDS] = seconds }.let {}

    suspend fun setFocusAllowRead(allow: Boolean) =
        store.edit { it[KEY_FOCUS_ALLOW_READ] = allow }.let {}

    suspend fun setFocusAllowWait(allow: Boolean) =
        store.edit { it[KEY_FOCUS_ALLOW_WAIT] = allow }.let {}

    // ---- notifications -----------------------------------------------------

    val notificationsEnabled: Flow<Boolean> =
        store.data.map { it[KEY_NOTIFICATIONS_ENABLED] ?: false }

    suspend fun setNotificationsEnabled(enabled: Boolean) =
        store.edit { it[KEY_NOTIFICATIONS_ENABLED] = enabled }.let {}

    /**
     * Delivery times as minutes-past-midnight, sorted, 1..4 entries.
     * Stored as CSV because DataStore's string-set is unordered and we care
     * about order for display.
     */
    val notificationTimes: Flow<List<Int>> = store.data.map { prefs ->
        prefs[KEY_NOTIFICATION_TIMES]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in 0..(24 * 60 - 1) }
            ?.distinct()
            ?.sorted()
            ?.take(MAX_NOTIFICATION_TIMES)
            ?: DEFAULT_NOTIFICATION_TIMES
    }

    suspend fun setNotificationTimes(minutes: List<Int>) = store.edit { prefs ->
        prefs[KEY_NOTIFICATION_TIMES] = minutes
            .filter { it in 0..(24 * 60 - 1) }
            .distinct()
            .sorted()
            .take(MAX_NOTIFICATION_TIMES)
            .joinToString(",")
    }.let {}

    /**
     * Everything the [VerseSelector] needs, as one flow so a settings change
     * can't leave the selector reading a half-updated combination.
     */
    val verseSettings: Flow<VerseSettings> = store.data.map { prefs ->
        VerseSettings(
            weights = PoolWeights(
                struggle = prefs[KEY_WEIGHT_STRUGGLE]?.toDouble()
                    ?: PoolWeights.DEFAULT_STRUGGLE,
                popular = prefs[KEY_WEIGHT_POPULAR]?.toDouble()
                    ?: PoolWeights.DEFAULT_POPULAR,
                core = prefs[KEY_WEIGHT_CORE]?.toDouble() ?: PoolWeights.DEFAULT_CORE,
            ).normalised(),
            cooldown = CooldownWindow.fromDays(
                prefs[KEY_COOLDOWN_DAYS] ?: CooldownWindow.DEFAULT.days,
            ),
            rotation = RotationInterval.fromHours(
                prefs[KEY_ROTATION_HOURS] ?: RotationInterval.DEFAULT.hours,
            ),
            perSurfaceCooldown = prefs[KEY_PER_SURFACE_COOLDOWN] ?: false,
            struggleTags = prefs[KEY_STRUGGLE_TAGS]
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?: emptyList(),
        )
    }

    /** Stored raw (un-normalised) so the sliders can show what the user set. */
    val rawWeights: Flow<PoolWeights> = store.data.map { prefs ->
        PoolWeights(
            struggle = prefs[KEY_WEIGHT_STRUGGLE]?.toDouble() ?: PoolWeights.DEFAULT_STRUGGLE,
            popular = prefs[KEY_WEIGHT_POPULAR]?.toDouble() ?: PoolWeights.DEFAULT_POPULAR,
            core = prefs[KEY_WEIGHT_CORE]?.toDouble() ?: PoolWeights.DEFAULT_CORE,
        )
    }

    suspend fun setWeights(weights: PoolWeights) {
        val normalised = weights.normalised()
        store.edit {
            it[KEY_WEIGHT_STRUGGLE] = normalised.struggle.toFloat()
            it[KEY_WEIGHT_POPULAR] = normalised.popular.toFloat()
            it[KEY_WEIGHT_CORE] = normalised.core.toFloat()
        }
    }

    /** Ordered, highest priority first. */
    suspend fun setStruggleTags(tags: List<String>) =
        store.edit { it[KEY_STRUGGLE_TAGS] = tags.joinToString(",") }.let {}

    suspend fun setCooldownDays(days: Int) =
        store.edit { it[KEY_COOLDOWN_DAYS] = days }.let {}

    suspend fun setRotationHours(hours: Int) =
        store.edit { it[KEY_ROTATION_HOURS] = hours }.let {}

    suspend fun setPerSurfaceCooldown(enabled: Boolean) =
        store.edit { it[KEY_PER_SURFACE_COOLDOWN] = enabled }.let {}

    suspend fun setAutoLaunchSingleResult(enabled: Boolean) =
        store.edit { it[KEY_AUTO_LAUNCH] = enabled }.let {}

    suspend fun setDoubleTapToLock(enabled: Boolean) =
        store.edit { it[KEY_DOUBLE_TAP_LOCK] = enabled }.let {}

    suspend fun setOnboardingSeen(seen: Boolean) =
        store.edit { it[KEY_ONBOARDING_SEEN] = seen }.let {}

    companion object {
        private val KEY_AUTO_LAUNCH = booleanPreferencesKey("auto_launch_single_result")
        private val KEY_DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_to_lock")
        private val KEY_ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        private val KEY_FAVOURITES_SEEDED = booleanPreferencesKey("favourites_seeded")
        private val KEY_ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        private val KEY_THEME = stringPreferencesKey("theme_id")
        private val KEY_STRUGGLE_TAGS = stringPreferencesKey("struggle_tags")
        private val KEY_WEIGHT_STRUGGLE = floatPreferencesKey("weight_struggle")
        private val KEY_WEIGHT_POPULAR = floatPreferencesKey("weight_popular")
        private val KEY_WEIGHT_CORE = floatPreferencesKey("weight_core")
        private val KEY_COOLDOWN_DAYS = intPreferencesKey("cooldown_days")
        private val KEY_ROTATION_HOURS = intPreferencesKey("rotation_hours")
        private val KEY_PER_SURFACE_COOLDOWN = booleanPreferencesKey("per_surface_cooldown")
        private val KEY_THEME_FAMILY = stringPreferencesKey("theme_family")
        private val KEY_BACKGROUND_MODE = stringPreferencesKey("background_mode")
        private val KEY_FIXED_BACKGROUND = stringPreferencesKey("fixed_background")
        private val KEY_GRAYSCALE = booleanPreferencesKey("grayscale")
        private val KEY_READER_TEXT_SCALE = floatPreferencesKey("reader_text_scale")
        private val KEY_TRANSLATION = stringPreferencesKey("translation")
        private val KEY_SHARE_WORDMARK = booleanPreferencesKey("share_wordmark")
        private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val KEY_NOTIFICATION_TIMES = stringPreferencesKey("notification_times")
        private val KEY_SHOW_WEATHER = booleanPreferencesKey("show_weather")
        private val KEY_SHOW_CALENDAR = booleanPreferencesKey("show_calendar")
        private val KEY_SHOW_BATTERY = booleanPreferencesKey("show_battery")
        private val KEY_LANGUAGE_TAG = stringPreferencesKey("language_tag")
        private val KEY_CLOCK_24H = booleanPreferencesKey("clock_24h")
        private val KEY_FOCUS_READ_MINUTES = intPreferencesKey("focus_read_minutes")
        private val KEY_FOCUS_WAIT_SECONDS = intPreferencesKey("focus_wait_seconds")
        private val KEY_FOCUS_ALLOW_READ = booleanPreferencesKey("focus_allow_read")
        private val KEY_FOCUS_ALLOW_WAIT = booleanPreferencesKey("focus_allow_wait")
        private val KEY_FOCUS_ALLOW_CLOSE = booleanPreferencesKey("focus_allow_close")

        const val DEFAULT_TRANSLATION = "WEB"
        const val MAX_NOTIFICATION_TIMES = 4

        /** One verse, mid-morning. Deliberately modest until the user asks for more. */
        val DEFAULT_NOTIFICATION_TIMES = listOf(9 * 60)
    }
}

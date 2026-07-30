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
    val autoLaunchSingleResult: Flow<Boolean> =
        store.data.map { it[KEY_AUTO_LAUNCH] ?: false }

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

    private companion object {
        val KEY_AUTO_LAUNCH = booleanPreferencesKey("auto_launch_single_result")
        val KEY_DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_to_lock")
        val KEY_ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val KEY_FAVOURITES_SEEDED = booleanPreferencesKey("favourites_seeded")
        val KEY_ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val KEY_THEME = stringPreferencesKey("theme_id")
        val KEY_STRUGGLE_TAGS = stringPreferencesKey("struggle_tags")
        val KEY_WEIGHT_STRUGGLE = floatPreferencesKey("weight_struggle")
        val KEY_WEIGHT_POPULAR = floatPreferencesKey("weight_popular")
        val KEY_WEIGHT_CORE = floatPreferencesKey("weight_core")
        val KEY_COOLDOWN_DAYS = intPreferencesKey("cooldown_days")
        val KEY_ROTATION_HOURS = intPreferencesKey("rotation_hours")
        val KEY_PER_SURFACE_COOLDOWN = booleanPreferencesKey("per_surface_cooldown")
        val KEY_THEME_FAMILY = stringPreferencesKey("theme_family")
        val KEY_BACKGROUND_MODE = stringPreferencesKey("background_mode")
        val KEY_FIXED_BACKGROUND = stringPreferencesKey("fixed_background")
        val KEY_GRAYSCALE = booleanPreferencesKey("grayscale")
    }
}

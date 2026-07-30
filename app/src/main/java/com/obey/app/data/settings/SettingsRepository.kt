package com.obey.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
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
    }
}

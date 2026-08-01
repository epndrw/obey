package com.obey.app.launcher

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Applies the chosen interface language.
 *
 * Deliberately not AppCompat. `AppCompatDelegate.setApplicationLocales` is the
 * usual route, but pulling AppCompat into a Compose-only app to set one Locale
 * is a poor trade — wrapping the base Context does the same job in a few lines
 * and works identically on every API level this app supports.
 *
 * Once the Configuration carries the locale, everything downstream follows for
 * free: `stringResource` picks values-cs, and composables reading
 * `LocalConfiguration.current.locales[0]` format dates in that language.
 */
object AppLocale {

    /**
     * The language tag, readable without suspending.
     *
     * `attachBaseContext` runs before anything can await DataStore, so the
     * chosen tag is mirrored into SharedPreferences purely so it can be read
     * synchronously here. DataStore stays the source of truth; this is a cache.
     */
    fun current(context: Context): String? =
        prefs(context).getString(KEY_LANGUAGE_TAG, null)?.takeIf { it.isNotBlank() }

    fun remember(context: Context, languageTag: String) {
        prefs(context).edit().putString(KEY_LANGUAGE_TAG, languageTag).commit()
    }

    /**
     * Wrap a base Context so resources resolve in the chosen language.
     *
     * Returns the context unchanged when no language has been chosen, so a fresh
     * install still follows the phone's own language rather than forcing English.
     */
    fun wrap(base: Context): Context {
        val tag = current(base) ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)

        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale) // Arabic must mirror the layout
        return base.createConfigurationContext(configuration)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private const val PREFS_NAME = "obey_locale"
    private const val KEY_LANGUAGE_TAG = "language_tag"
}

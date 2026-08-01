package com.obey.app.data

import android.content.Context
import com.obey.app.data.apps.AppRepository
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.data.language.LanguageCatalogue
import com.obey.app.data.language.LanguageRepository
import com.obey.app.data.limits.LimitsRepository
import com.obey.app.data.reader.ReaderRepository
import com.obey.app.data.theme.BackgroundCatalog
import com.obey.app.data.verse.BibleTextSource
import com.obey.app.data.verse.VerseRepository
import com.obey.app.theme.legibility.BackgroundAnalyzer
import com.obey.app.data.weather.NullWeatherProvider
import com.obey.app.data.weather.WeatherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency injection.
 *
 * No Hilt on purpose: this app has a handful of singletons and one process, so a
 * container built by hand is faster to reason about than annotation processing.
 * Everything is lazy, so nothing is constructed until first use.
 */
class AppContainer(private val context: Context) {

    /** Outlives any screen; used for work that must not die with a ViewModel. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: ObeyDatabase by lazy { ObeyDatabase.create(context) }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(context) }

    val weatherProvider: WeatherProvider by lazy { NullWeatherProvider() }

    val verseRepository: VerseRepository by lazy {
        VerseRepository(
            context = context.applicationContext,
            dao = database.verseDao(),
            themeDao = database.themeDao(),
            settings = settingsRepository,
            bible = bibleTextSource,
        )
    }

    /** Shared so the reader and the verse system open the Bible file once. */
    private val bibleTextSource: BibleTextSource by lazy {
        BibleTextSource(context.applicationContext)
    }

    val limitsRepository: LimitsRepository by lazy {
        LimitsRepository(database.limitsDao())
    }

    val readerRepository: ReaderRepository by lazy {
        ReaderRepository(
            dao = database.readerDao(),
            themeDao = database.themeDao(),
            bible = bibleTextSource,
        )
    }

    val languageCatalogue: LanguageCatalogue by lazy {
        LanguageCatalogue(context.applicationContext)
    }

    val languageRepository: LanguageRepository by lazy {
        LanguageRepository(
            context = context.applicationContext,
            catalogue = languageCatalogue,
            bible = bibleTextSource,
            settings = settingsRepository,
        )
    }

    val backgroundCatalog: BackgroundCatalog by lazy {
        BackgroundCatalog(context.applicationContext)
    }

    val backgroundAnalyzer: BackgroundAnalyzer by lazy {
        BackgroundAnalyzer(context.applicationContext, database.themeDao())
    }

    val appRepository: AppRepository by lazy {
        AppRepository(
            context = context.applicationContext,
            dao = database.appDao(),
            settings = settingsRepository,
            scope = applicationScope,
        )
    }
}

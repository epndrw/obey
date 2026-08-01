package com.obey.app.data.language

import android.content.Context
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.data.verse.BibleTextSource
import com.obey.app.launcher.AppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/** How a language appears in the picker. */
sealed interface PackState {
    /** Present on disk and ready to use. */
    data object Installed : PackState

    /** Published and fetchable; [sizeBytes] is what the download will cost. */
    data class Available(val sizeBytes: Long) : PackState

    /** 0f..1f, or null while the server has not reported a length yet. */
    data class Downloading(val fraction: Float?) : PackState

    data class Failed(val reason: String?) : PackState

    /** Listed so the language is visible, but no pack has been published yet. */
    data object Unpublished : PackState
}

data class LanguageRow(
    val pack: LanguagePack,
    val state: PackState,
    val isActive: Boolean,
)

/**
 * The one place that knows which language is chosen and which Bibles are on disk.
 *
 * Switching language and installing its Bible are separate steps on purpose: the
 * interface can change the instant it is tapped, because its strings are bundled,
 * while the ~8.5 MB of scripture arrives when it arrives. Until it does, verses
 * fall back to English rather than showing nothing.
 */
class LanguageRepository(
    private val context: Context,
    private val catalogue: LanguageCatalogue,
    private val bible: BibleTextSource,
    private val settings: SettingsRepository,
) {

    /** Codes currently downloading, keyed to progress. Not persisted. */
    private val _downloads = MutableStateFlow<Map<String, PackState>>(emptyMap())
    val downloads = _downloads.asStateFlow()

    val rows: Flow<List<LanguageRow>> =
        combine(settings.languageTag, _downloads) { activeTag, downloading ->
            val installed = bible.installedTranslations().toSet()
            catalogue.packs.map { pack ->
                LanguageRow(
                    pack = pack,
                    state = downloading[pack.translationCode] ?: when {
                        pack.isBundled || pack.translationCode in installed -> PackState.Installed
                        pack.isDownloadable -> PackState.Available(pack.sizeBytes)
                        else -> PackState.Unpublished
                    },
                    isActive = pack.languageTag == (activeTag ?: catalogue.english.languageTag),
                )
            }
        }

    fun setDownloadState(translationCode: String, state: PackState?) {
        _downloads.value = _downloads.value.toMutableMap().apply {
            if (state == null) remove(translationCode) else put(translationCode, state)
        }
    }

    /**
     * Switch the app to [pack].
     *
     * Scripture only follows if that language's Bible is actually on disk;
     * otherwise the translation stays English and the caller is expected to
     * start a download. Writing a translation code with no file behind it would
     * blank every verse in the app.
     */
    suspend fun activate(pack: LanguagePack) = withContext(Dispatchers.IO) {
        settings.setLanguageTag(pack.languageTag)
        AppLocale.remember(context, pack.languageTag)

        val hasScripture = pack.isBundled || bible.isInstalled(pack.translationCode)
        settings.setTranslation(
            if (hasScripture) pack.translationCode else BibleTextSource.DEFAULT_TRANSLATION,
        )
    }

    /** Called once a download lands, to point scripture at the new pack. */
    suspend fun onPackInstalled(pack: LanguagePack) = withContext(Dispatchers.IO) {
        setDownloadState(pack.translationCode, null)
        if (settings.languageTagOnce() == pack.languageTag) {
            settings.setTranslation(pack.translationCode)
        }
    }

    /** Frees a language's disk space; English is never removable. */
    suspend fun delete(pack: LanguagePack): Boolean = withContext(Dispatchers.IO) {
        if (pack.isBundled) return@withContext false
        val deleted = bible.deletePack(pack.translationCode)
        // The active language just lost its scripture; fall back rather than
        // leaving every verse blank.
        if (deleted && settings.translationOnce() == pack.translationCode) {
            settings.setTranslation(BibleTextSource.DEFAULT_TRANSLATION)
        }
        deleted
    }

    /** Bytes occupied by downloaded packs, English excluded (it is in the APK). */
    suspend fun downloadedBytes(): Long = withContext(Dispatchers.IO) {
        bible.installedTranslations()
            .filterNot { it == BibleTextSource.DEFAULT_TRANSLATION }
            .sumOf { bible.databaseFile(it).length() }
    }
}

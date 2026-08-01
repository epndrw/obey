package com.obey.app.data.language

import android.content.Context
import com.obey.app.data.settings.SettingsRepository
import com.obey.app.data.verse.BibleTextSource
import com.obey.app.launcher.AppLocale
import kotlinx.coroutines.Dispatchers
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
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

    private val workManager = WorkManager.getInstance(context)

    /**
     * Download state read from WorkManager rather than kept in memory.
     *
     * A download outlives the picker screen and even the process, so the only
     * honest source for "is this downloading, and how far" is the job itself.
     * Re-collecting also re-reads which files are on disk, so a pack that has
     * just landed flips to Installed without anything having to poll.
     */
    val rows: Flow<List<LanguageRow>> = combine(
        settings.languageTag,
        workManager.getWorkInfosByTagFlow(LanguagePackWorker.TAG_LANGUAGE_PACK),
    ) { activeTag, workInfos ->
        val installed = bible.installedTranslations().toSet()
        val jobs = workInfos.associateBy { info ->
            info.progress.getString(LanguagePackWorker.KEY_CODE)
                ?: info.outputData.getString(LanguagePackWorker.KEY_CODE)
                ?: info.tags.firstOrNull { it.startsWith(LanguagePackWorker.CODE_TAG_PREFIX) }
                    ?.removePrefix(LanguagePackWorker.CODE_TAG_PREFIX)
        }

        catalogue.packs.map { pack ->
            val onDisk = pack.isBundled || pack.translationCode in installed
            val job = jobs[pack.translationCode]

            LanguageRow(
                pack = pack,
                state = when {
                    onDisk -> PackState.Installed
                    job != null && !job.state.isFinished -> PackState.Downloading(job.fraction())
                    job?.state == WorkInfo.State.FAILED ->
                        PackState.Failed(job.outputData.getString(LanguagePackWorker.KEY_REASON))

                    pack.isDownloadable -> PackState.Available(pack.sizeBytes)
                    else -> PackState.Unpublished
                },
                isActive = pack.languageTag == (activeTag ?: catalogue.english.languageTag),
            )
        }
    }
        // installedTranslations() lists a directory; that must not happen on the
        // main thread every time a download reports progress.
        .flowOn(Dispatchers.IO)

    /** Begin fetching [pack]'s Bible; joins an existing download if one is running. */
    fun download(pack: LanguagePack) {
        if (!pack.isDownloadable) return
        if (bible.isInstalled(pack.translationCode)) return
        LanguagePackWorker.enqueue(context, pack)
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

    /**
     * Make the Bible match the chosen language, if its pack is on disk.
     *
     * Idempotent and safe to call often: it is how a download that lands
     * minutes later, or a pack deleted behind the app's back, both end up
     * reflected without anyone having to fire an event at the right moment.
     */
    suspend fun syncTranslation() = withContext(Dispatchers.IO) {
        val tag = settings.languageTagOnce() ?: return@withContext
        val pack = catalogue.byLanguageTag(tag) ?: return@withContext
        val wanted = if (pack.isBundled || bible.isInstalled(pack.translationCode)) {
            pack.translationCode
        } else {
            BibleTextSource.DEFAULT_TRANSLATION
        }
        if (settings.translationOnce() != wanted) settings.setTranslation(wanted)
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

/** Progress as 0f..1f, or null when the server never reported a length. */
private fun WorkInfo.fraction(): Float? {
    val bytes = progress.getLong(LanguagePackWorker.KEY_BYTES, 0L)
    val total = progress.getLong(LanguagePackWorker.KEY_TOTAL, -1L)
    if (total <= 0L || bytes <= 0L) return null
    return (bytes.toFloat() / total).coerceIn(0f, 1f)
}

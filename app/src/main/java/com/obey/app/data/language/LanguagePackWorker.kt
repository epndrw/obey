package com.obey.app.data.language

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.obey.app.data.verse.BibleTextSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Downloads one language's Bible.
 *
 * A WorkManager job rather than a coroutine on a screen: an 8 MB download must
 * not die because the user swiped away from the picker, and it should retry by
 * itself when the connection comes back.
 *
 * The file is only trusted once its SHA-256 matches the catalogue. A Bible is
 * the one thing in this app that must never be silently corrupt, and a truncated
 * download is far more likely than a malicious one.
 */
class LanguagePackWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val code = inputData.getString(KEY_CODE) ?: return@withContext Result.failure()
        val pack = LanguageCatalogue(applicationContext).byTranslation(code)
            ?: return@withContext Result.failure(reason("unknown language pack"))
        val url = pack.url ?: return@withContext Result.failure(reason("pack not published"))
        val expected = pack.sha256 ?: return@withContext Result.failure(reason("no checksum"))

        // Staged in the cache directory so a failed attempt never leaves debris
        // among the real databases.
        val staged = File(applicationContext.cacheDir, "$code.db.gz")
        val target = applicationContext.getDatabasePath(BibleTextSource.fileNameFor(code))

        try {
            val bytes = download(url, staged)
            if (bytes <= 0L) return@withContext retryOrFail("empty download")

            val actual = sha256(staged)
            if (!actual.equals(expected, ignoreCase = true)) {
                // Almost always a truncated or proxy-mangled transfer. Deleting
                // means the retry starts clean rather than resuming garbage.
                staged.delete()
                return@withContext retryOrFail("checksum mismatch")
            }

            target.parentFile?.mkdirs()
            val unpacked = File(target.parentFile, "${target.name}.tmp")
            GZIPInputStream(staged.inputStream().buffered()).use { input ->
                unpacked.outputStream().use { output -> input.copyTo(output) }
            }
            if (!unpacked.renameTo(target)) {
                unpacked.delete()
                return@withContext retryOrFail("could not install pack")
            }

            Result.success(workDataOf(KEY_CODE to code))
        } catch (permanent: PermanentFailure) {
            // Nothing about waiting will make a missing file appear.
            Log.w(TAG, "language pack $code cannot be downloaded", permanent)
            Result.failure(reason(permanent.message ?: "unavailable"))
        } catch (error: Exception) {
            Log.w(TAG, "language pack $code failed", error)
            retryOrFail(error.message ?: "download failed")
        } finally {
            staged.delete()
        }
    }

    /** @return bytes written, reporting progress as it goes. */
    private suspend fun download(url: String, destination: File): Long {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true // GitHub redirects release assets to a CDN
        }

        return try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${connection.responseCode}")
            }
            // -1 when the CDN uses chunked encoding; the UI then shows an
            // indeterminate bar rather than a fake percentage.
            val total = connection.contentLengthLong

            var written = 0L
            var lastReported = 0L
            connection.inputStream.buffered().use { input ->
                destination.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read

                        // Throttled: setProgress crosses a process boundary, so
                        // reporting every 8 kB chunk would cost more than the copy.
                        if (written - lastReported >= PROGRESS_STEP_BYTES) {
                            lastReported = written
                            setProgress(
                                workDataOf(
                                    KEY_BYTES to written,
                                    KEY_TOTAL to total,
                                ),
                            )
                        }
                    }
                }
            }
            written
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Retry a few times for transient trouble, then stop and tell the user. */
    private fun retryOrFail(reason: String): Result =
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure(reason(reason))

    private fun reason(message: String): Data = workDataOf(KEY_REASON to message)

    /** A failure that retrying cannot fix. */
    private class PermanentFailure(message: String) : Exception(message)

    companion object {
        const val KEY_CODE = "translation_code"
        const val KEY_BYTES = "bytes"
        const val KEY_TOTAL = "total"
        const val KEY_REASON = "reason"
        const val TAG_LANGUAGE_PACK = "language-pack"
        const val CODE_TAG_PREFIX = "code:"

        private const val TIMEOUT_MS = 30_000
        private const val PROGRESS_STEP_BYTES = 256 * 1024
        private const val MAX_ATTEMPTS = 3
        private const val TAG = "LanguagePackWorker"

        fun uniqueNameFor(code: String): String = "language-pack-$code"

        /**
         * Start (or join) the download for [pack].
         *
         * KEEP rather than REPLACE: tapping a language twice should attach to the
         * download already running, not restart it from zero.
         */
        fun enqueue(context: Context, pack: LanguagePack) {
            val request = OneTimeWorkRequestBuilder<LanguagePackWorker>()
                .setInputData(workDataOf(KEY_CODE to pack.translationCode))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .addTag(TAG_LANGUAGE_PACK)
                // Carries the code even before the job has reported progress,
                // so a queued download can still be matched to its language.
                .addTag("$CODE_TAG_PREFIX${pack.translationCode}")
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueNameFor(pack.translationCode),
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}

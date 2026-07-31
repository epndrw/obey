package com.obey.app.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.obey.app.ObeyApplication
import java.util.concurrent.TimeUnit

/**
 * Nightly housekeeping.
 *
 * WorkManager is right for this and wrong for the notifications: its minimum
 * period is 15 minutes and it makes no punctuality promise, which is fine for
 * pruning history and useless for "show me a verse at 09:00".
 */
class MaintenanceWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ObeyApplication ?: return Result.success()
        return runCatching {
            // Re-seeds the corpus if an update shipped new verses, and prunes
            // history that can no longer affect any cooldown window.
            app.container.verseRepository.runMaintenance()
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val UNIQUE_NAME = "obey-nightly-maintenance"

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(6, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}

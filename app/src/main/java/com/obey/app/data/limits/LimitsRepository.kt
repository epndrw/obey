package com.obey.app.data.limits

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** A limited app plus how much of today's budget is gone. */
data class LimitStatus(
    val packageName: String,
    val limitSeconds: Int,
    val usedSeconds: Long,
    val enabled: Boolean,
) {
    val remainingSeconds: Long get() = (limitSeconds - usedSeconds).coerceAtLeast(0)
    val isOverLimit: Boolean get() = enabled && usedSeconds >= limitSeconds
}

class LimitsRepository(private val dao: LimitsDao) {

    fun observeLimits(): Flow<List<AppLimitEntity>> = dao.observeLimits()

    fun observeUsageToday(date: LocalDate = LocalDate.now()): Flow<List<AppUsageDailyEntity>> =
        dao.observeUsageOn(date.toEpochDay())

    suspend fun setLimit(packageName: String, limitSeconds: Int) = withContext(Dispatchers.IO) {
        dao.upsertLimit(AppLimitEntity(packageName, limitSeconds, enabled = true))
    }

    suspend fun setEnabled(packageName: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        val existing = dao.limitFor(packageName) ?: return@withContext
        dao.upsertLimit(existing.copy(enabled = enabled))
    }

    suspend fun removeLimit(packageName: String) = withContext(Dispatchers.IO) {
        dao.removeLimit(packageName)
    }

    suspend fun enabledLimits(): List<AppLimitEntity> = withContext(Dispatchers.IO) {
        dao.enabledLimits()
    }

    /** Record time observed in [packageName]. Called by the monitor with small deltas. */
    suspend fun addUsage(
        packageName: String,
        seconds: Long,
        date: LocalDate = LocalDate.now(),
    ) = withContext(Dispatchers.IO) {
        if (seconds <= 0) return@withContext
        dao.addUsage(packageName, date.toEpochDay(), seconds)
    }

    suspend fun usedToday(packageName: String, date: LocalDate = LocalDate.now()): Long =
        withContext(Dispatchers.IO) { dao.usageFor(packageName, date.toEpochDay()) ?: 0L }

    suspend fun statusFor(
        packageName: String,
        date: LocalDate = LocalDate.now(),
    ): LimitStatus? = withContext(Dispatchers.IO) {
        val limit = dao.limitFor(packageName) ?: return@withContext null
        LimitStatus(
            packageName = packageName,
            limitSeconds = limit.limitSeconds,
            usedSeconds = dao.usageFor(packageName, date.toEpochDay()) ?: 0L,
            enabled = limit.enabled,
        )
    }

    // ---- bypass grants -----------------------------------------------------

    suspend fun grantBypass(
        packageName: String,
        durationMillis: Long,
        reason: BypassReason,
        now: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        dao.insertGrant(
            BypassGrantEntity(
                packageName = packageName,
                expiresAt = now + durationMillis,
                reason = reason.name,
            ),
        )
    }

    /** True while the user may keep using [packageName] past its limit. */
    suspend fun hasActiveGrant(
        packageName: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean = withContext(Dispatchers.IO) {
        dao.activeGrant(packageName, now) != null
    }

    suspend fun activeGrantExpiry(
        packageName: String,
        now: Long = System.currentTimeMillis(),
    ): Long? = withContext(Dispatchers.IO) { dao.activeGrant(packageName, now)?.expiresAt }

    /** Housekeeping: usage older than a month and expired grants are dead weight. */
    suspend fun prune(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        dao.pruneUsageBefore(LocalDate.now().minusDays(RETAIN_USAGE_DAYS).toEpochDay())
        dao.pruneGrantsBefore(now - RETAIN_GRANTS_MILLIS)
    }

    private companion object {
        const val RETAIN_USAGE_DAYS = 35L
        const val RETAIN_GRANTS_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}

/** Focus settings that shape the overlay and its dismissal options. */
data class FocusSettings(
    val readMinutes: Int = DEFAULT_READ_MINUTES,
    val waitSeconds: Int = DEFAULT_WAIT_SECONDS,
    val allowRead: Boolean = true,
    val allowWait: Boolean = true,
    val allowClose: Boolean = true,
) {
    companion object {
        const val DEFAULT_READ_MINUTES = 5
        const val DEFAULT_WAIT_SECONDS = 30
        val READ_OPTIONS = listOf(2, 5, 10)
        val WAIT_OPTIONS = listOf(30, 60)

        /** Offered after the user confirms they want to close. */
        val CLOSE_BYPASS_MINUTES = listOf(15, 30)
    }
}

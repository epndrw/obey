package com.obey.app.data.limits

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A daily cap the user set on one app. */
@Entity(tableName = "app_limits")
data class AppLimitEntity(
    @PrimaryKey val packageName: String,
    val limitSeconds: Int,
    val enabled: Boolean = true,
)

/**
 * Time spent in one app on one day.
 *
 * Keyed by (package, epochDay) so "today" is integer maths and yesterday's
 * total can never leak into today's budget.
 */
@Entity(tableName = "app_usage_daily", primaryKeys = ["packageName", "epochDay"])
data class AppUsageDailyEntity(
    val packageName: String,
    val epochDay: Long,
    val secondsUsed: Long,
)

/**
 * Permission to keep using an app past its limit, until [expiresAt].
 *
 * Rows are kept rather than deleted so "why am I not being interrupted" is
 * answerable, and so [reason] can inform future defaults.
 */
@Entity(tableName = "bypass_grants", indices = [Index("packageName"), Index("expiresAt")])
data class BypassGrantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val expiresAt: Long,
    val reason: String,
)

/** How the user got past the overlay. */
enum class BypassReason {
    /** Completed the reading requirement. */
    READ,

    /** Sat through the countdown. */
    WAITED,

    /** Closed it and confirmed. */
    CLOSED,
}

@Dao
interface LimitsDao {

    // ---- limits ------------------------------------------------------------

    @Upsert
    suspend fun upsertLimit(limit: AppLimitEntity)

    @Query("DELETE FROM app_limits WHERE packageName = :packageName")
    suspend fun removeLimit(packageName: String)

    @Query("SELECT * FROM app_limits")
    fun observeLimits(): Flow<List<AppLimitEntity>>

    @Query("SELECT * FROM app_limits WHERE enabled = 1")
    suspend fun enabledLimits(): List<AppLimitEntity>

    @Query("SELECT * FROM app_limits WHERE packageName = :packageName AND enabled = 1")
    suspend fun limitFor(packageName: String): AppLimitEntity?

    // ---- usage -------------------------------------------------------------

    /**
     * Accumulate rather than overwrite: the monitor reports small deltas, and a
     * crash between deltas can only lose the unflushed tail.
     */
    @Query(
        """
        INSERT INTO app_usage_daily(packageName, epochDay, secondsUsed)
        VALUES (:packageName, :epochDay, :seconds)
        ON CONFLICT(packageName, epochDay)
        DO UPDATE SET secondsUsed = secondsUsed + :seconds
        """,
    )
    suspend fun addUsage(packageName: String, epochDay: Long, seconds: Long)

    @Query(
        "SELECT secondsUsed FROM app_usage_daily WHERE packageName = :packageName AND epochDay = :epochDay",
    )
    suspend fun usageFor(packageName: String, epochDay: Long): Long?

    @Query("SELECT * FROM app_usage_daily WHERE epochDay = :epochDay")
    fun observeUsageOn(epochDay: Long): Flow<List<AppUsageDailyEntity>>

    @Query("DELETE FROM app_usage_daily WHERE epochDay < :before")
    suspend fun pruneUsageBefore(before: Long)

    // ---- grants ------------------------------------------------------------

    @Upsert
    suspend fun insertGrant(grant: BypassGrantEntity)

    @Query(
        "SELECT * FROM bypass_grants WHERE packageName = :packageName AND expiresAt > :now ORDER BY expiresAt DESC LIMIT 1",
    )
    suspend fun activeGrant(packageName: String, now: Long): BypassGrantEntity?

    @Query("DELETE FROM bypass_grants WHERE expiresAt < :before")
    suspend fun pruneGrantsBefore(before: Long)
}

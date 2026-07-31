package com.obey.app.data.reader

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Where the user was last reading in a given book. */
@Entity(tableName = "reading_progress")
data class ReadingProgressEntity(
    @PrimaryKey val bookNumber: Int,
    val chapter: Int,
    val verse: Int,
    val updatedAt: Long,
)

/**
 * Seconds spent in the reader, per day.
 *
 * Keyed by epoch day rather than a timestamp string so "today" is unambiguous
 * and comparisons are integer maths. Prompt 5 reads this to decide whether the
 * user has earned their way past a blocked app.
 */
@Entity(tableName = "daily_reading")
data class DailyReadingEntity(
    @PrimaryKey val epochDay: Long,
    val seconds: Long,
)

@Dao
interface ReaderDao {

    @Upsert
    suspend fun upsertProgress(progress: ReadingProgressEntity)

    @Query("SELECT * FROM reading_progress WHERE bookNumber = :bookNumber")
    suspend fun progressFor(bookNumber: Int): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress ORDER BY updatedAt DESC LIMIT 1")
    suspend fun mostRecentProgress(): ReadingProgressEntity?

    @Query("SELECT seconds FROM daily_reading WHERE epochDay = :epochDay")
    suspend fun secondsOn(epochDay: Long): Long?

    @Query("SELECT seconds FROM daily_reading WHERE epochDay = :epochDay")
    fun observeSecondsOn(epochDay: Long): Flow<Long?>

    /**
     * Accumulate rather than overwrite, so several reader sessions in one day
     * add up and a crash mid-session can only lose the unflushed tail.
     */
    @Query(
        """
        INSERT INTO daily_reading(epochDay, seconds) VALUES (:epochDay, :seconds)
        ON CONFLICT(epochDay) DO UPDATE SET seconds = seconds + :seconds
        """,
    )
    suspend fun addSeconds(epochDay: Long, seconds: Long)
}

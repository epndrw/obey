package com.obey.app.data.theme

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.obey.app.theme.legibility.LegibilityPlan
import com.obey.app.theme.legibility.TextTone
import kotlinx.coroutines.flow.Flow

/**
 * Cached output of the legibility analysis.
 *
 * Keyed by (background, text rect) so it is computed once per image rather than
 * on every recomposition -- decoding and sampling a bitmap during composition
 * would drop frames on every rotation.
 */
@Entity(tableName = "legibility_cache")
data class LegibilityCacheEntity(
    @PrimaryKey val cacheKey: String,
    val tone: String,
    val scrimAlpha: Float,
    val blurRadiusDp: Float,
    val contrastRatio: Double,
) {
    fun toPlan() = LegibilityPlan(
        tone = TextTone.valueOf(tone),
        scrimAlpha = scrimAlpha,
        blurRadiusDp = blurRadiusDp,
        contrastRatio = contrastRatio,
    )

    companion object {
        fun from(cacheKey: String, plan: LegibilityPlan) = LegibilityCacheEntity(
            cacheKey = cacheKey,
            tone = plan.tone.name,
            scrimAlpha = plan.scrimAlpha,
            blurRadiusDp = plan.blurRadiusDp,
            contrastRatio = plan.contrastRatio,
        )
    }
}

/** Verses the user chose to keep, with an optional personal note. */
@Entity(tableName = "saved_verses")
data class SavedVerseEntity(
    @PrimaryKey val verseId: String,
    val savedAt: Long,
    val bookNumber: Int = 0,
    val chapter: Int = 0,
    val verseStart: Int = 0,
    val verseEnd: Int = 0,
    val note: String? = null,
)

@Dao
interface ThemeDao {

    @Query("SELECT * FROM legibility_cache WHERE cacheKey = :cacheKey")
    suspend fun legibility(cacheKey: String): LegibilityCacheEntity?

    @Upsert
    suspend fun upsertLegibility(entity: LegibilityCacheEntity)

    @Upsert
    suspend fun saveVerse(entity: SavedVerseEntity)

    @Query("DELETE FROM saved_verses WHERE verseId = :verseId")
    suspend fun unsaveVerse(verseId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM saved_verses WHERE verseId = :verseId)")
    suspend fun isSaved(verseId: String): Boolean

    @Query("SELECT * FROM saved_verses ORDER BY savedAt DESC")
    fun observeSaved(): Flow<List<SavedVerseEntity>>

    @Query("SELECT * FROM saved_verses ORDER BY savedAt DESC")
    suspend fun allSaved(): List<SavedVerseEntity>

    @Query("UPDATE saved_verses SET note = :note WHERE verseId = :verseId")
    suspend fun setNote(verseId: String, note: String?)
}

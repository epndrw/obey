package com.obey.app.data.apps

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    /**
     * LEFT JOIN so apps with no prefs row still appear; the null columns are
     * defaulted in [toAppItem].
     */
    @Query(
        """
        SELECT c.*,
               p.customLabel AS customLabel,
               p.isHidden AS isHidden,
               p.isFavourite AS isFavourite,
               p.favouriteOrder AS favouriteOrder,
               p.launchCount AS launchCount
        FROM cached_apps c
        LEFT JOIN app_prefs p ON c.componentKey = p.componentKey
        """,
    )
    fun observeAll(): Flow<List<AppWithPrefs>>

    @Upsert
    suspend fun upsertApps(apps: List<CachedAppEntity>)

    @Query("DELETE FROM cached_apps")
    suspend fun deleteAllApps()

    /**
     * Wipe and rewrite the cache.
     *
     * Deliberately NOT "DELETE WHERE componentKey NOT IN (:keys)": that binds one
     * SQL variable per installed app and SQLite's variable limit is only 999 on
     * older Android, so a device with many apps would throw. Nothing user-owned
     * lives in this table (that's app_prefs), so a full replace is safe. Room
     * fires invalidation only on commit, so observers never see the empty state.
     */
    @Transaction
    suspend fun replaceAll(apps: List<CachedAppEntity>) {
        deleteAllApps()
        upsertApps(apps)
    }

    @Upsert
    suspend fun upsertPrefs(prefs: AppPrefsEntity)

    @Query("SELECT * FROM app_prefs WHERE componentKey = :componentKey")
    suspend fun prefsFor(componentKey: String): AppPrefsEntity?

    @Query("SELECT * FROM app_prefs WHERE isFavourite = 1")
    suspend fun favourites(): List<AppPrefsEntity>

    @Query("SELECT COUNT(*) FROM app_prefs WHERE isFavourite = 1")
    suspend fun favouriteCount(): Int

    /** Read-modify-write helper so callers never have to build a whole prefs row. */
    @Transaction
    suspend fun updatePrefs(componentKey: String, transform: (AppPrefsEntity) -> AppPrefsEntity) {
        val existing = prefsFor(componentKey) ?: AppPrefsEntity(componentKey = componentKey)
        upsertPrefs(transform(existing))
    }
}

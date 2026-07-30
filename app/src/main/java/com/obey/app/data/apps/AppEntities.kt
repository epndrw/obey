package com.obey.app.data.apps

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A launchable activity as reported by the system.
 *
 * This table is a cache: it is rebuilt from LauncherApps whenever packages
 * change, so nothing the user cares about may live here.
 */
@Entity(tableName = "cached_apps")
data class CachedAppEntity(
    @PrimaryKey val componentKey: String,
    val packageName: String,
    val className: String,
    val userSerial: Long,
    val label: String,
)

/**
 * Everything the *user* decided about an app.
 *
 * Deliberately a separate table from [CachedAppEntity]: a package refresh wipes
 * and rewrites the cache, and renames/hides/favourites must survive that. Rows
 * here are keyed by the same componentKey but are never deleted by a refresh.
 */
@Entity(tableName = "app_prefs")
data class AppPrefsEntity(
    @PrimaryKey val componentKey: String,
    val customLabel: String? = null,
    val isHidden: Boolean = false,
    val isFavourite: Boolean = false,
    val favouriteOrder: Int = 0,
    val launchCount: Int = 0,
)

/** Join row: the system's view of an app plus the user's overrides, if any. */
data class AppWithPrefs(
    @Embedded val app: CachedAppEntity,
    val customLabel: String?,
    val isHidden: Boolean?,
    val isFavourite: Boolean?,
    val favouriteOrder: Int?,
    val launchCount: Int?,
)

/** Domain model used by the UI. */
data class AppItem(
    val componentKey: String,
    val packageName: String,
    val className: String,
    val userSerial: Long,
    val systemLabel: String,
    val customLabel: String?,
    val isHidden: Boolean,
    val isFavourite: Boolean,
    val favouriteOrder: Int,
    val launchCount: Int,
) {
    /** What we actually draw: the user's rename if they set one. */
    val displayLabel: String get() = customLabel?.takeIf { it.isNotBlank() } ?: systemLabel
}

fun AppWithPrefs.toAppItem(): AppItem = AppItem(
    componentKey = app.componentKey,
    packageName = app.packageName,
    className = app.className,
    userSerial = app.userSerial,
    systemLabel = app.label,
    customLabel = customLabel,
    isHidden = isHidden ?: false,
    isFavourite = isFavourite ?: false,
    favouriteOrder = favouriteOrder ?: 0,
    launchCount = launchCount ?: 0,
)

/**
 * Stable identity for a launchable activity.
 *
 * Includes the user serial so the same app in a work profile is a distinct entry
 * rather than colliding with the personal-profile copy.
 */
fun componentKeyOf(packageName: String, className: String, userSerial: Long): String =
    "$packageName/$className#$userSerial"

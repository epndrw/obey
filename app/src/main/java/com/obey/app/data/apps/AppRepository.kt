package com.obey.app.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import androidx.core.net.toUri
import com.obey.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for the app list.
 *
 * Uses LauncherApps rather than PackageManager: PackageManager only sees the
 * current user, so work-profile apps would silently vanish. LauncherApps is also
 * the only API that can launch into another profile.
 */
class AppRepository(
    private val context: Context,
    private val dao: AppDao,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {

    private val launcherApps =
        context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager =
        context.getSystemService(Context.USER_SERVICE) as UserManager

    private val allApps: Flow<List<AppItem>> =
        dao.observeAll().map { rows -> rows.map { it.toAppItem() } }

    /** Everything not hidden, alphabetical. Backs the drawer and search. */
    val visibleApps: Flow<List<AppItem>> = allApps.map { apps ->
        apps.filterNot { it.isHidden }.sortedBy { it.displayLabel.lowercase() }
    }

    /** The home screen's short list, in the user's chosen order. */
    val favourites: Flow<List<AppItem>> = allApps.map { apps ->
        apps.filter { it.isFavourite && !it.isHidden }
            .sortedWith(compareBy({ it.favouriteOrder }, { it.displayLabel.lowercase() }))
    }

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refreshAsync()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refreshAsync()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refreshAsync()

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) = refreshAsync()

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) = refreshAsync()
    }

    /**
     * Begin tracking installs/uninstalls/updates. Called once at process start;
     * the callback is what makes a newly installed app searchable without
     * restarting the launcher.
     */
    fun start() {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        refreshAsync()
    }

    private fun refreshAsync() {
        scope.launch { refresh() }
    }

    /** Re-reads the system app list into the cache table. */
    suspend fun refresh() = withContext(Dispatchers.Default) {
        val entities = userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            // null package == "every launchable activity for this profile"
            launcherApps.getActivityList(null, user).map { info ->
                CachedAppEntity(
                    componentKey = componentKeyOf(
                        info.componentName.packageName,
                        info.componentName.className,
                        serial,
                    ),
                    packageName = info.componentName.packageName,
                    className = info.componentName.className,
                    userSerial = serial,
                    label = info.label.toString(),
                )
            }
        }

        dao.replaceAll(entities)
        seedDefaultFavourites(entities)
    }

    /**
     * First run only: promote the first four apps alphabetically so the home
     * screen isn't empty before the user has chosen anything.
     *
     * Gated on a persisted flag rather than "are there no favourites?", so a user
     * who deliberately clears every favourite doesn't get four back the next time
     * they install something.
     */
    private suspend fun seedDefaultFavourites(entities: List<CachedAppEntity>) {
        if (entities.isEmpty()) return
        if (settings.favouritesSeeded()) return

        entities.sortedBy { it.label.lowercase() }
            .take(DEFAULT_FAVOURITE_COUNT)
            .forEachIndexed { index, entity ->
                dao.updatePrefs(entity.componentKey) {
                    it.copy(isFavourite = true, favouriteOrder = index)
                }
            }

        settings.setFavouritesSeeded(true)
    }

    // ---- user actions ------------------------------------------------------

    fun launch(item: AppItem) {
        val user = userHandleFor(item.userSerial) ?: return
        val component = ComponentName(item.packageName, item.className)
        runCatching { launcherApps.startMainActivity(component, user, null, null) }
            .onSuccess { scope.launch { recordLaunch(item.componentKey) } }
    }

    private suspend fun recordLaunch(componentKey: String) {
        dao.updatePrefs(componentKey) { it.copy(launchCount = it.launchCount + 1) }
    }

    suspend fun rename(componentKey: String, newLabel: String?) {
        dao.updatePrefs(componentKey) { it.copy(customLabel = newLabel?.takeIf(String::isNotBlank)) }
    }

    suspend fun setHidden(componentKey: String, hidden: Boolean) {
        dao.updatePrefs(componentKey) {
            // A hidden app cannot also sit on the home screen.
            if (hidden) it.copy(isHidden = true, isFavourite = false) else it.copy(isHidden = false)
        }
    }

    /** @return false if the favourites list is already full. */
    suspend fun setFavourite(componentKey: String, favourite: Boolean): Boolean {
        if (favourite && dao.favouriteCount() >= MAX_FAVOURITES) return false
        val nextOrder = dao.favourites().maxOfOrNull { it.favouriteOrder }?.plus(1) ?: 0
        dao.updatePrefs(componentKey) {
            it.copy(isFavourite = favourite, favouriteOrder = if (favourite) nextOrder else 0)
        }
        return true
    }

    fun openAppInfo(item: AppItem) {
        val user = userHandleFor(item.userSerial) ?: return
        val component = ComponentName(item.packageName, item.className)
        runCatching { launcherApps.startAppDetailsActivity(component, user, null, null) }
    }

    fun requestUninstall(item: AppItem) {
        val intent = Intent(Intent.ACTION_DELETE, "package:${item.packageName}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun userHandleFor(serial: Long): UserHandle? =
        userManager.getUserForSerialNumber(serial)

    private companion object {
        const val DEFAULT_FAVOURITE_COUNT = 4
        const val MAX_FAVOURITES = 8
    }
}

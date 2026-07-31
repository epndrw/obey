package com.obey.app.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * The off-ramp.
 *
 * Leaving must be as easy as arriving. Nothing here is grudging, delayed, or
 * hidden behind a confirmation designed to change the user's mind.
 *
 * Two separate exits:
 *  - stop being the home screen entirely (system settings), and
 *  - keep every other feature while giving up only the launcher.
 *
 * The second works because the HOME intent-filter lives on an activity-alias
 * rather than on HomeActivity itself, so disabling the alias removes Obey from
 * the home-app picker while the monitor service, verse notifications, reader and
 * saved verses carry on untouched. HomeActivity keeps its own LAUNCHER filter,
 * so the app stays reachable from the drawer and the user can never be locked
 * out of undoing this.
 */
object LauncherRole {

    private const val ALIAS = "com.obey.app.launcher.HomeAlias"

    private fun alias(context: Context) = ComponentName(context.packageName, ALIAS)

    /** Is Obey currently offering itself as a home screen? */
    fun isLauncherEnabled(context: Context): Boolean {
        val state = context.packageManager.getComponentEnabledSetting(alias(context))
        return state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    /** Is Obey the CURRENT default home app? */
    fun isCurrentDefault(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager
            .resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /**
     * Turn the launcher half of the app on or off.
     *
     * DONT_KILL_APP so the monitor service is not torn down by the change —
     * the entire point is that everything else keeps working.
     */
    fun setLauncherEnabled(context: Context, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            alias(context),
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            PackageManager.DONT_KILL_APP,
        )
    }

    /** The system's own home-app picker, so the user can choose freely. */
    fun homeSettingsIntent(): Intent =
        Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

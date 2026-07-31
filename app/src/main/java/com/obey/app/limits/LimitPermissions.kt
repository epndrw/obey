package com.obey.app.limits

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.net.toUri

/** Live status of everything the focus feature depends on. */
data class PermissionStatus(
    val usageAccess: Boolean,
    val overlay: Boolean,
    val batteryUnrestricted: Boolean,
)

/**
 * The two special-access permissions the whole feature rests on, plus battery
 * optimisation.
 *
 * Both are "special access": they cannot be requested with a runtime dialog, only
 * by sending the user into a specific Settings page. That is why each gets its
 * own explanation screen rather than a bare button.
 */
object LimitPermissions {

    fun status(context: Context) = PermissionStatus(
        usageAccess = hasUsageAccess(context),
        overlay = hasOverlay(context),
        batteryUnrestricted = isIgnoringBatteryOptimisations(context),
    )

    /**
     * Usage access is an app-op, not a permission, so checkSelfPermission is
     * useless here. This is the documented way to read it.
     */
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlay(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isIgnoringBatteryOptimisations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: false

    fun usageAccessIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun overlayIntent(context: Context): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        "package:${context.packageName}".toUri(),
    )

    /**
     * Opens the battery-optimisation exemption prompt.
     *
     * Deliberately NOT auto-requested: it is a heavyweight ask, and the honest
     * framing is that the monitor may be killed without it rather than that the
     * app is broken.
     */
    fun batteryOptimisationIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData("package:${context.packageName}".toUri())
}

/** Per-manufacturer autostart guidance. */
data class OemGuidance(
    val manufacturer: String,
    val steps: List<String>,
    val intents: List<Intent>,
)

/**
 * OEM autostart guidance.
 *
 * On these manufacturers the monitor service is killed silently regardless of
 * anything Android's own APIs promise. This is the single largest source of
 * "the app stopped working" complaints for every app in this category, so the
 * guidance is first-class rather than a FAQ entry.
 *
 * The deep-link intents are best-effort: they are undocumented, vary by firmware
 * and disappear between versions, so every one is tried inside runCatching and
 * the written steps stand alone if none resolve.
 */
object OemAutostart {

    private val XIAOMI = listOf(
        ComponentName(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity",
        ),
    )
    private val SAMSUNG = listOf(
        ComponentName(
            "com.samsung.android.lool",
            "com.samsung.android.sm.ui.battery.BatteryActivity",
        ),
    )
    private val HUAWEI = listOf(
        ComponentName(
            "com.huawei.systemmanager",
            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        ),
    )
    private val OPPO = listOf(
        ComponentName(
            "com.coloros.safecenter",
            "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        ),
    )
    private val ONEPLUS = listOf(
        ComponentName(
            "com.oneplus.security",
            "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        ),
    )

    /** Null when the device is not one of the known offenders. */
    fun guidanceFor(manufacturer: String = Build.MANUFACTURER): OemGuidance? {
        val name = manufacturer.lowercase()
        return when {
            name.contains("xiaomi") || name.contains("redmi") || name.contains("poco") ->
                OemGuidance(
                    "Xiaomi",
                    listOf(
                        "Security → Permissions → Autostart → enable Obey",
                        "Settings → Apps → Obey → Battery saver → No restrictions",
                        "Recents → hold the Obey card → the padlock, to keep it alive",
                    ),
                    intents(XIAOMI),
                )

            name.contains("samsung") -> OemGuidance(
                "Samsung",
                listOf(
                    "Settings → Battery → Background usage limits",
                    "Turn OFF “Put unused apps to sleep”",
                    "Remove Obey from Sleeping apps and Deep sleeping apps",
                    "Add Obey to “Never sleeping apps”",
                    "Settings → Apps → Obey → Battery → Unrestricted",
                ),
                intents(SAMSUNG),
            )

            name.contains("huawei") || name.contains("honor") -> OemGuidance(
                "Huawei",
                listOf(
                    "Phone Manager → Startup manager → set Obey to Manage manually",
                    "Enable Auto-launch, Secondary launch and Run in background",
                    "Settings → Battery → App launch → Obey → Manage manually",
                ),
                intents(HUAWEI),
            )

            name.contains("oppo") || name.contains("realme") -> OemGuidance(
                "Oppo",
                listOf(
                    "Settings → Battery → App battery management → Obey → Allow background",
                    "Security Center → Privacy permissions → Startup manager → enable Obey",
                ),
                intents(OPPO),
            )

            name.contains("oneplus") -> OemGuidance(
                "OnePlus",
                listOf(
                    "Settings → Battery → Battery optimisation → Obey → Don't optimise",
                    "Settings → Apps → Obey → Battery → Allow background activity",
                    "Recents → hold the Obey card → Lock",
                ),
                intents(ONEPLUS),
            )

            else -> null
        }
    }

    private fun intents(components: List<ComponentName>): List<Intent> =
        components.map { Intent().setComponent(it) }

    /** @return true if one of the deep links actually resolved and opened. */
    fun openFirstAvailable(context: Context, guidance: OemGuidance): Boolean {
        for (intent in guidance.intents) {
            val opened = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (opened) return true
        }
        return false
    }
}

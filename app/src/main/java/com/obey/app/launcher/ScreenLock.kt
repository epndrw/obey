package com.obey.app.launcher

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import com.obey.app.R

/**
 * Device-admin receiver whose ONLY declared policy is force-lock.
 *
 * This exists so double-tap-to-lock can work without AccessibilityService, which
 * this project must never use. Device admin is a heavy permission, so the
 * corresponding setting is opt-in and off by default.
 */
class LockDeviceAdminReceiver : DeviceAdminReceiver()

object ScreenLock {

    private fun adminComponent(context: Context) =
        ComponentName(context.applicationContext, LockDeviceAdminReceiver::class.java)

    private fun policyManager(context: Context) =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    /** Has the user granted device-admin? */
    fun isGranted(context: Context): Boolean =
        policyManager(context).isAdminActive(adminComponent(context))

    /** @return false if admin isn't granted, so the caller can prompt instead. */
    fun lockNow(context: Context): Boolean {
        if (!isGranted(context)) return false
        return runCatching { policyManager(context).lockNow() }.isSuccess
    }

    /** The system's "activate device admin?" screen, with our explanation. */
    fun requestIntent(context: Context) =
        android.content.Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                context.getString(R.string.device_admin_explanation),
            )
}

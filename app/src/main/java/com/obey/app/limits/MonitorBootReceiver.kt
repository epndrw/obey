package com.obey.app.limits

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.obey.app.ObeyApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restarts the monitor after a reboot or an app update.
 *
 * Without this the service silently stops existing the first time the phone
 * restarts, and limits quietly stop working — which the user would experience
 * as the feature being broken rather than as a permission problem.
 */
class MonitorBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pending = goAsync()
        val app = context.applicationContext as? ObeyApplication
        if (app == null) {
            pending.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Only start if there is actually something to enforce; a
                // permanent notification for no reason is user-hostile.
                if (app.container.limitsRepository.enabledLimits().isNotEmpty() &&
                    LimitPermissions.hasUsageAccess(context)
                ) {
                    UsageMonitorService.start(context)
                }
            } catch (error: Throwable) {
                Log.e(TAG, "monitor restart failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "MonitorBootReceiver"
    }
}

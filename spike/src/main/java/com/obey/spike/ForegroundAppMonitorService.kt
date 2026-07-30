package com.obey.spike

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Polls the foreground app every 2 seconds and raises the overlay when the user's
 * chosen target app comes to the front.
 *
 * A foreground service is used rather than WorkManager because WorkManager's
 * minimum periodic interval is 15 minutes -- far too coarse for this.
 */
class ForegroundAppMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pollJob: Job? = null

    private lateinit var detector: ForegroundAppDetector
    private lateinit var overlayController: OverlayController

    /** Stops the overlay reappearing instantly after the user closes it. */
    private var suppressedForCurrentVisit = false

    override fun onCreate() {
        super.onCreate()
        detector = ForegroundAppDetector(this)
        overlayController = OverlayController(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        SpikeState.serviceRunning.value = true
        if (pollJob == null) {
            pollJob = scope.launch { pollLoop() }
        }
        return START_STICKY
    }

    private suspend fun pollLoop() {
        while (scope.isActive) {
            // queryEvents does real work; keep it off the main thread.
            val current = withContext(Dispatchers.IO) { detector.poll() }

            SpikeState.foregroundPackage.value = current
            SpikeState.pollCount.value += 1

            updateOverlayFor(current)
            delay(POLL_INTERVAL_MS)
        }
    }

    private fun updateOverlayFor(currentPackage: String?) {
        val target = SpikeState.targetPackage.value

        if (target != null && currentPackage == target) {
            if (!suppressedForCurrentVisit && !overlayController.isShowing) {
                overlayController.show(onClose = { suppressedForCurrentVisit = true })
            }
        } else {
            // Left the target app: drop the overlay and re-arm for next time.
            if (overlayController.isShowing) overlayController.hide()
            suppressedForCurrentVisit = false
        }
    }

    private fun startAsForeground() {
        val notification: Notification =
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .build()

        // From API 34 the service type must be passed to startForeground as well
        // as declared in the manifest, or the system throws.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        scope.cancel()
        pollJob = null
        overlayController.hide()
        SpikeState.serviceRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val POLL_INTERVAL_MS = 2_000L
        const val CHANNEL_ID = "obey_spike_monitor"
        const val NOTIFICATION_ID = 1
    }
}

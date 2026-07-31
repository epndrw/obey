package com.obey.app.limits

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.obey.app.ObeyApplication
import com.obey.app.R
import com.obey.app.data.limits.LimitsRepository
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
 * Watches which app is in the foreground and enforces daily limits.
 *
 * Built on UsageStatsManager and TYPE_APPLICATION_OVERLAY only, per the
 * architectural rule. There is no AccessibilityService anywhere in this app.
 *
 * Battery discipline is not optional here — a service that polls every 1.5s
 * around the clock would be indefensible:
 *  - screen off stops the loop dead (no timer, no wakeups)
 *  - only limited apps accumulate time
 *  - the interval backs off to 5s once no limited app has been near the
 *    foreground for 10 minutes
 * See [PollingPolicy], which holds those rules and is unit tested.
 */
class UsageMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollJob: Job? = null

    private lateinit var tracker: ForegroundAppTracker
    private lateinit var limits: LimitsRepository
    private lateinit var overlay: LimitOverlayController

    private val policy = PollingPolicy()

    @Volatile private var screenOn: Boolean = true
    private var lastLimitedForegroundAt: Long? = null
    private var lastPollAt: Long = 0L

    /** Rate limit: never re-show the overlay for a package inside 60 seconds. */
    private val lastOverlayShownAt = mutableMapOf<String, Long>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    // Events during the off period were never observed, so start
                    // clean rather than attributing a gap to whatever was last seen.
                    tracker.reset()
                    lastPollAt = System.currentTimeMillis()
                    restartLoop()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    restartLoop()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val container = (application as ObeyApplication).container
        tracker = ForegroundAppTracker(this)
        limits = container.limitsRepository
        overlay = LimitOverlayController(this, container)

        createChannel()
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
        )

        screenOn = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        lastPollAt = System.currentTimeMillis()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        restartLoop()
        return START_STICKY
    }

    private fun restartLoop() {
        pollJob?.cancel()
        pollJob = scope.launch { loop() }
    }

    private suspend fun loop() {
        while (scope.isActive) {
            val now = System.currentTimeMillis()
            val enabled = limits.enabledLimits()
            val limitedPackages = enabled.map { it.packageName }.toSet()

            val current = if (screenOn && limitedPackages.isNotEmpty()) {
                withContext(Dispatchers.IO) { tracker.poll(now) }
            } else {
                null
            }

            val isLimited = policy.shouldAccumulate(current, limitedPackages)
            if (isLimited) lastLimitedForegroundAt = now

            val interval = policy.nextIntervalMillis(
                screenOn = screenOn,
                anyLimitsConfigured = limitedPackages.isNotEmpty(),
                limitedAppInForeground = isLimited,
                millisSinceLimitedAppForeground = lastLimitedForegroundAt?.let { now - it },
            )

            if (interval == null) {
                // Nothing to do. Park until a screen or limits change wakes us
                // via restartLoop(), rather than spinning.
                lastPollAt = now
                return
            }

            if (isLimited && current != null) {
                accumulateAndMaybeBlock(current, now)
            }

            lastPollAt = now
            delay(interval)
        }
    }

    private suspend fun accumulateAndMaybeBlock(packageName: String, now: Long) {
        // Attribute only the elapsed slice, and only if it is plausible. A long
        // gap means the loop was parked (screen off), not that they used the app.
        val elapsed = now - lastPollAt
        if (elapsed in 1..MAX_ATTRIBUTABLE_GAP_MS) {
            limits.addUsage(packageName, elapsed / 1000)
        }

        val status = limits.statusFor(packageName) ?: return
        if (!status.isOverLimit) return
        if (limits.hasActiveGrant(packageName, now)) return

        val lastShown = lastOverlayShownAt[packageName]
        if (lastShown != null && now - lastShown < OVERLAY_RATE_LIMIT_MS) return

        lastOverlayShownAt[packageName] = now
        withContext(Dispatchers.Main) { overlay.show(packageName) }
    }

    private fun startAsForeground() {
        val notification: Notification =
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.monitor_notification_title))
                .setContentText(getString(R.string.monitor_notification_text))
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setOngoing(true)
                .build()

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

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.monitor_channel_name),
            // LOW: it must be visible and honest, but it is not an alert.
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.monitor_channel_desc)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        overlay.hide()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "usage_monitor"
        const val NOTIFICATION_ID = 2001

        /** Never re-show for the same package inside this window. */
        const val OVERLAY_RATE_LIMIT_MS = 60_000L

        /** A gap longer than this means the loop was parked, not that time was spent. */
        private const val MAX_ATTRIBUTABLE_GAP_MS = 15_000L

        private const val TAG = "UsageMonitorService"

        fun start(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, UsageMonitorService::class.java))
            }.onFailure { Log.w(TAG, "could not start monitor", it) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, UsageMonitorService::class.java)) }
        }
    }
}

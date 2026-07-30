package com.obey.spike

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

/**
 * Works out which app is currently in the foreground using UsageStatsManager.
 *
 * The naive version of this ("query the last 10 seconds, take the most recent
 * resume event") is subtly broken: if you sit inside one app for a while without
 * switching, that window contains no events at all and you get back null.
 *
 * So this class is deliberately stateful. Each poll asks only for events *since
 * the previous poll* and remembers the last resumed package across calls, which
 * means a steady foreground app keeps reporting correctly.
 */
class ForegroundAppDetector(context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastKnownPackage: String? = null

    /** First poll looks back far enough to catch the resume that already happened. */
    private var windowStart: Long = System.currentTimeMillis() - INITIAL_LOOKBACK_MS

    fun poll(): String? {
        val now = System.currentTimeMillis()
        val events = usageStatsManager.queryEvents(windowStart, now)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            // ACTIVITY_RESUMED (API 29+) and the deprecated MOVE_TO_FOREGROUND
            // (API 21+) are the same underlying value. Using the deprecated name
            // keeps this correct all the way down to our minSdk of 26.
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                lastKnownPackage = event.packageName
            }
        }

        // Overlap slightly so an event landing exactly on the boundary isn't lost.
        windowStart = now - POLL_OVERLAP_MS
        return lastKnownPackage
    }

    private companion object {
        const val INITIAL_LOOKBACK_MS = 60 * 60 * 1000L // 1 hour
        const val POLL_OVERLAP_MS = 1_000L
    }
}

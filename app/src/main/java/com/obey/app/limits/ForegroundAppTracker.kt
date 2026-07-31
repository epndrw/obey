package com.obey.app.limits

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context

/**
 * Works out which app is in the foreground, from UsageStatsManager events.
 *
 * NOT AccessibilityService. See the architectural rule in CLAUDE.md: this app
 * must never use it, and UsageStatsManager is the sanctioned way to answer
 * "what is the user looking at".
 *
 * Stateful on purpose. Querying a fixed recent window and taking the last
 * resume event returns nothing whenever the user sits still inside one app,
 * because that window contains no events at all. This remembers the last
 * resumed package across polls, so a steady foreground app keeps reporting.
 */
class ForegroundAppTracker(context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastKnownPackage: String? = null
    private var windowStart: Long = System.currentTimeMillis() - INITIAL_LOOKBACK_MS

    /** @return the package now in the foreground, or null if never established. */
    fun poll(now: Long = System.currentTimeMillis()): String? {
        val events = usageStatsManager.queryEvents(windowStart, now)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                EVENT_ACTIVITY_RESUMED -> lastKnownPackage = event.packageName

                // A pause only clears state if it is the app we thought was in
                // front; a background app pausing tells us nothing.
                EVENT_ACTIVITY_PAUSED ->
                    if (event.packageName == lastKnownPackage) lastKnownPackage = null
            }
        }

        windowStart = now - POLL_OVERLAP_MS
        return lastKnownPackage
    }

    /** Forget state, e.g. after the screen was off and events were missed. */
    fun reset(now: Long = System.currentTimeMillis()) {
        lastKnownPackage = null
        windowStart = now - INITIAL_LOOKBACK_MS
    }

    private companion object {
        /**
         * ACTIVITY_RESUMED / ACTIVITY_PAUSED are API 29+ names for the values
         * that MOVE_TO_FOREGROUND / MOVE_TO_BACKGROUND carried since API 21.
         * The constants are inlined, so referring to them by value keeps this
         * correct all the way down to our minSdk of 26 without a deprecation.
         */
        const val EVENT_ACTIVITY_RESUMED = 1
        const val EVENT_ACTIVITY_PAUSED = 2

        const val INITIAL_LOOKBACK_MS = 60 * 60 * 1000L
        const val POLL_OVERLAP_MS = 2_000L
    }
}

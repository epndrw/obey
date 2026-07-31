package com.obey.app.limits

/**
 * Decides how often — or whether — to poll UsageStatsManager.
 *
 * Pure and injectable so the battery rules can be unit tested without a device.
 *
 * A note on one rule. The brief says "stop polling when the foreground app is
 * not on the limit list". Taken literally that is self-defeating: if we stop
 * polling while Chrome is open we can never notice the user switching into
 * Instagram, and the limit would never fire. What it must mean, and what this
 * implements, is: do not *accumulate* time for unlimited apps, and drop to the
 * slow interval once no limited app has been near the foreground for a while.
 * Screen-off is the case where polling genuinely stops dead.
 */
class PollingPolicy(
    private val fastIntervalMillis: Long = FAST_INTERVAL_MS,
    private val slowIntervalMillis: Long = SLOW_INTERVAL_MS,
    private val idleBackoffMillis: Long = IDLE_BACKOFF_MS,
) {

    /** @return the interval to wait before the next poll, or null to stop entirely. */
    fun nextIntervalMillis(
        screenOn: Boolean,
        anyLimitsConfigured: Boolean,
        limitedAppInForeground: Boolean,
        millisSinceLimitedAppForeground: Long?,
        now: Long = 0,
    ): Long? {
        // Nothing to look at: the user cannot be using an app.
        if (!screenOn) return null

        // No limits at all means nothing this service could ever act on.
        if (!anyLimitsConfigured) return null

        if (limitedAppInForeground) return fastIntervalMillis

        // Recently in a limited app: stay responsive, they may switch back.
        val since = millisSinceLimitedAppForeground
        if (since != null && since < idleBackoffMillis) return fastIntervalMillis

        return slowIntervalMillis
    }

    /** Only limited apps consume budget; everything else is none of our business. */
    fun shouldAccumulate(packageName: String?, limitedPackages: Set<String>): Boolean =
        packageName != null && packageName in limitedPackages

    companion object {
        /** 1500ms gives sub-5-second detection of crossing a limit. */
        const val FAST_INTERVAL_MS = 1_500L
        const val SLOW_INTERVAL_MS = 5_000L
        const val IDLE_BACKOFF_MS = 10 * 60 * 1000L
    }
}

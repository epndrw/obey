package com.obey.app.limits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PollingPolicyTest {

    private val policy = PollingPolicy()

    @Test
    fun `screen off stops polling entirely`() {
        assertNull(
            policy.nextIntervalMillis(
                screenOn = false,
                anyLimitsConfigured = true,
                limitedAppInForeground = true,
                millisSinceLimitedAppForeground = 0,
            ),
        )
    }

    @Test
    fun `no configured limits stops polling entirely`() {
        assertNull(
            policy.nextIntervalMillis(
                screenOn = true,
                anyLimitsConfigured = false,
                limitedAppInForeground = false,
                millisSinceLimitedAppForeground = null,
            ),
        )
    }

    @Test
    fun `a limited app in the foreground polls fast`() {
        assertEquals(
            PollingPolicy.FAST_INTERVAL_MS,
            policy.nextIntervalMillis(
                screenOn = true,
                anyLimitsConfigured = true,
                limitedAppInForeground = true,
                millisSinceLimitedAppForeground = 0,
            ),
        )
    }

    @Test
    fun `stays fast just after leaving a limited app`() {
        assertEquals(
            PollingPolicy.FAST_INTERVAL_MS,
            policy.nextIntervalMillis(
                screenOn = true,
                anyLimitsConfigured = true,
                limitedAppInForeground = false,
                millisSinceLimitedAppForeground = 9 * 60 * 1000L,
            ),
        )
    }

    @Test
    fun `backs off after ten idle minutes`() {
        assertEquals(
            PollingPolicy.SLOW_INTERVAL_MS,
            policy.nextIntervalMillis(
                screenOn = true,
                anyLimitsConfigured = true,
                limitedAppInForeground = false,
                millisSinceLimitedAppForeground = 10 * 60 * 1000L,
            ),
        )
    }

    @Test
    fun `never having seen a limited app uses the slow interval`() {
        assertEquals(
            PollingPolicy.SLOW_INTERVAL_MS,
            policy.nextIntervalMillis(
                screenOn = true,
                anyLimitsConfigured = true,
                limitedAppInForeground = false,
                millisSinceLimitedAppForeground = null,
            ),
        )
    }

    @Test
    fun `the backoff boundary is exact`() {
        val justUnder = policy.nextIntervalMillis(
            screenOn = true,
            anyLimitsConfigured = true,
            limitedAppInForeground = false,
            millisSinceLimitedAppForeground = PollingPolicy.IDLE_BACKOFF_MS - 1,
        )
        val exactly = policy.nextIntervalMillis(
            screenOn = true,
            anyLimitsConfigured = true,
            limitedAppInForeground = false,
            millisSinceLimitedAppForeground = PollingPolicy.IDLE_BACKOFF_MS,
        )
        assertEquals(PollingPolicy.FAST_INTERVAL_MS, justUnder)
        assertEquals(PollingPolicy.SLOW_INTERVAL_MS, exactly)
    }

    // ---- accumulation ------------------------------------------------------

    @Test
    fun `only limited apps accumulate time`() {
        val limited = setOf("com.instagram.android", "com.zhiliaoapp.musically")

        assertTrue(policy.shouldAccumulate("com.instagram.android", limited))
        assertFalse(policy.shouldAccumulate("com.android.chrome", limited))
        assertFalse(policy.shouldAccumulate(null, limited))
    }

    @Test
    fun `fast interval detects a crossing within five seconds`() {
        // The gate requires the limit to fire within 5s of the threshold.
        assertTrue(
            "poll interval must leave room to detect and react inside 5s",
            PollingPolicy.FAST_INTERVAL_MS * 2 < 5_000L,
        )
    }
}

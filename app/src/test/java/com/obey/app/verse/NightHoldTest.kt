package com.obey.app.verse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The verse must not rotate overnight.
 *
 * On an hourly rotation, a phone left alone from midnight to six would
 * otherwise burn six verses nobody reads, and every one of them would enter the
 * cooldown pool as if it had been seen.
 */
class NightHoldTest {

    private val zone = ZoneId.of("Europe/Prague")
    private val selector = VerseSelector(corpus = emptyList(), zone = zone)

    private fun millis(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 8, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun bucket(day: Int, hour: Int, minute: Int = 0): Long =
        selector.bucketOrdinal(millis(day, hour, minute), RotationInterval.HOURLY)

    @Test
    fun `every hour of the night shares one bucket`() {
        val night = listOf(
            bucket(11, 0, 1), bucket(11, 1), bucket(11, 2),
            bucket(11, 3), bucket(11, 4), bucket(11, 5, 59),
        )
        assertEquals("midnight to 06:00 must not advance", 1, night.toSet().size)
    }

    @Test
    fun `the night holds the verse from the previous evening`() {
        assertEquals(bucket(10, 23), bucket(11, 2))
    }

    @Test
    fun `rotation resumes at six`() {
        assertNotEquals(bucket(11, 5), bucket(11, 6))
    }

    @Test
    fun `daytime hours still rotate every hour`() {
        val daytime = (6..22).map { bucket(11, it) }
        assertEquals("each daytime hour is its own bucket", daytime.size, daytime.toSet().size)
    }

    @Test
    fun `consecutive nights are different buckets`() {
        // Holding must not mean freezing on the same verse indefinitely.
        assertNotEquals(bucket(11, 3), bucket(12, 3))
    }
}

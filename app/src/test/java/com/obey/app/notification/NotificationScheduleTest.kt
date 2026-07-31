package com.obey.app.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NotificationScheduleTest {

    @Test
    fun `a later slot today fires today`() {
        val now = LocalDateTime.of(2026, 7, 31, 8, 0)
        val next = NotificationSchedule.nextOccurrence(9 * 60, now)

        assertEquals(LocalDateTime.of(2026, 7, 31, 9, 0), next)
    }

    @Test
    fun `a slot already passed rolls to tomorrow`() {
        val now = LocalDateTime.of(2026, 7, 31, 10, 0)
        val next = NotificationSchedule.nextOccurrence(9 * 60, now)

        assertEquals(LocalDateTime.of(2026, 8, 1, 9, 0), next)
    }

    @Test
    fun `the exact slot minute rolls to tomorrow rather than firing twice`() {
        // Firing at exactly the trigger time would re-arm for the same instant
        // and deliver the verse twice.
        val now = LocalDateTime.of(2026, 7, 31, 9, 0)
        val next = NotificationSchedule.nextOccurrence(9 * 60, now)

        assertEquals(LocalDateTime.of(2026, 8, 1, 9, 0), next)
    }

    @Test
    fun `midnight is handled`() {
        val now = LocalDateTime.of(2026, 7, 31, 23, 30)
        val next = NotificationSchedule.nextOccurrence(0, now)

        assertEquals(LocalDateTime.of(2026, 8, 1, 0, 0), next)
    }

    @Test
    fun `crossing a month boundary works`() {
        val now = LocalDateTime.of(2026, 7, 31, 22, 0)
        val next = NotificationSchedule.nextOccurrence(7 * 60, now)

        assertEquals(LocalDateTime.of(2026, 8, 1, 7, 0), next)
    }

    @Test
    fun `every slot maps to a distinct request code`() {
        val codes = (0 until 24 * 60).map { NotificationSchedule.requestCode(it) }
        assertEquals("request codes must not collide", codes.size, codes.toSet().size)
    }

    @Test
    fun `re-arming from the fired time always moves forward`() {
        // Simulates the receiver: fire, re-arm, fire, re-arm across a week.
        var now = LocalDateTime.of(2026, 7, 31, 9, 0)
        val fired = mutableListOf<LocalDateTime>()

        repeat(7) {
            val next = NotificationSchedule.nextOccurrence(9 * 60, now)
            assertTrue("schedule went backwards", next.isAfter(now))
            fired += next
            now = next
        }

        assertEquals("one delivery per day", 7, fired.toSet().size)
        assertEquals(LocalDateTime.of(2026, 8, 7, 9, 0), fired.last())
    }

    @Test
    fun `four slots in a day each advance independently`() {
        val now = LocalDateTime.of(2026, 7, 31, 12, 30)
        val slots = listOf(7 * 60, 9 * 60, 15 * 60, 21 * 60)

        val next = slots.map { NotificationSchedule.nextOccurrence(it, now) }

        // The two morning slots have passed; the afternoon and evening have not.
        assertEquals(LocalDateTime.of(2026, 8, 1, 7, 0), next[0])
        assertEquals(LocalDateTime.of(2026, 8, 1, 9, 0), next[1])
        assertEquals(LocalDateTime.of(2026, 7, 31, 15, 0), next[2])
        assertEquals(LocalDateTime.of(2026, 7, 31, 21, 0), next[3])
    }
}

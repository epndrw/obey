package com.obey.app.verse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The order someone taps their struggles in is a statement about what they are
 * carrying, so the first must come round more often than the last.
 */
class StrugglePriorityTest {

    private val selector = VerseSelector(corpus = emptyList())

    @Test
    fun `turns decrease with priority`() {
        val order = selector.rotationOrder(3)
        val counts = order.groupingBy { it }.eachCount()

        assertEquals("first priority gets the most turns", 3, counts[0])
        assertEquals(2, counts[1])
        assertEquals("last priority still gets a turn", 1, counts[2])
        assertEquals(6, order.size)
    }

    @Test
    fun `every chosen struggle appears at least once`() {
        for (count in StruggleTags.MIN_SELECTION..StruggleTags.MAX_SELECTION) {
            val order = selector.rotationOrder(count)
            assertEquals(
                "all $count struggles must get a turn",
                count,
                order.toSet().size,
            )
        }
    }

    @Test
    fun `the top priority never repeats twice in a row`() {
        // Weighting must not mean clumping: three of the same verse-theme back
        // to back would read as the app being stuck.
        val order = selector.rotationOrder(4)
        val clumped = order.zipWithNext().count { (a, b) -> a == b }
        assertEquals("turns should be spread, not clumped: $order", 0, clumped)
    }

    @Test
    fun `a single struggle still works`() {
        assertEquals(listOf(0), selector.rotationOrder(1))
    }

    @Test
    fun `seven struggles still give the last one a turn`() {
        val order = selector.rotationOrder(StruggleTags.MAX_SELECTION)
        val counts = order.groupingBy { it }.eachCount()
        assertTrue("last priority is never starved", (counts[6] ?: 0) >= 1)
        assertTrue("first outranks last", counts.getValue(0) > counts.getValue(6))
    }
}

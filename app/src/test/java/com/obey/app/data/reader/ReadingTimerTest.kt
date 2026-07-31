package com.obey.app.data.reader

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTimerTest {

    private var clock = 0L
    private val persisted = mutableListOf<Long>()

    private fun timer() = ReadingTimer(
        monotonicMillis = { clock },
        persist = { persisted += it },
    )

    private fun advance(seconds: Long) {
        clock += seconds * 1_000
    }

    @Test
    fun `accumulates elapsed seconds`() = runTest {
        val timer = timer()
        timer.start()
        advance(30)
        timer.stop()

        assertEquals(listOf(30L), persisted)
    }

    @Test
    fun `several sessions add up`() = runTest {
        val timer = timer()
        timer.start(); advance(20); timer.stop()
        timer.start(); advance(40); timer.stop()

        assertEquals(60L, persisted.sum())
    }

    @Test
    fun `flush persists without stopping the clock`() = runTest {
        val timer = timer()
        timer.start()
        advance(10)
        timer.flush()
        assertTrue("timer should still be running", timer.isRunning)

        advance(15)
        timer.stop()

        assertEquals(25L, persisted.sum())
    }

    @Test
    fun `sub-second remainders are carried, not lost`() = runTest {
        val timer = timer()
        timer.start()
        // Three spans of 800ms = 2.4s. Naive truncation would persist 0.
        repeat(3) {
            clock += 800
            timer.flush()
        }
        timer.stop()

        assertEquals(2L, persisted.sum())
    }

    @Test
    fun `backgrounding then resuming keeps the earlier time`() = runTest {
        val timer = timer()
        timer.start()
        advance(45)
        timer.stop() // onPause

        advance(600) // away from the app; must not count

        timer.start() // onResume
        advance(15)
        timer.stop()

        assertEquals(60L, persisted.sum())
    }

    @Test
    fun `an implausibly long single span is discarded`() = runTest {
        val timer = timer()
        timer.start()
        advance(5 * 60 * 60) // 5 hours with the screen left open
        timer.stop()

        assertEquals("left-open time should not count", 0L, persisted.sum())
    }

    @Test
    fun `a backwards clock does not subtract time`() = runTest {
        val timer = timer()
        timer.start()
        clock -= 10_000
        timer.stop()

        assertTrue("no negative time", persisted.all { it >= 0 })
        assertEquals(0L, persisted.sum())
    }

    @Test
    fun `starting twice does not double count`() = runTest {
        val timer = timer()
        timer.start()
        advance(10)
        timer.start() // ignored
        advance(10)
        timer.stop()

        assertEquals(20L, persisted.sum())
    }

    @Test
    fun `stop when never started persists nothing`() = runTest {
        val timer = timer()
        timer.stop()
        assertTrue(persisted.isEmpty())
        assertFalse(timer.isRunning)
    }
}

package com.obey.app.limits

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadToContinueTest {

    @After
    fun tearDown() = ReadToContinue.clear()

    @Test
    fun `a fresh challenge is incomplete`() {
        ReadToContinue.begin("com.instagram.android", minutes = 5)
        val challenge = ReadToContinue.active

        assertNotNull(challenge)
        assertFalse(challenge!!.isComplete)
        assertEquals(300, challenge.requiredSeconds)
        assertEquals(300, challenge.remainingSeconds)
    }

    @Test
    fun `credit accumulates across separate reading sessions`() {
        ReadToContinue.begin("com.instagram.android", minutes = 5)

        assertNull("120s is not yet 300s", ReadToContinue.credit(120))
        assertEquals(180, ReadToContinue.active!!.remainingSeconds)

        assertNull("240s is still not 300s", ReadToContinue.credit(120))
        assertEquals(60, ReadToContinue.active!!.remainingSeconds)

        val completed = ReadToContinue.credit(60)
        assertNotNull("300s should complete it", completed)
        assertTrue(completed!!.isComplete)
    }

    @Test
    fun `completion is reported exactly once`() {
        ReadToContinue.begin("com.instagram.android", minutes = 2)

        assertNotNull(ReadToContinue.credit(120))
        // Further credit must not re-grant; the overlay would otherwise be
        // dismissible forever by a reader left open.
        assertNull(ReadToContinue.credit(120))
    }

    @Test
    fun `credit without a challenge does nothing`() {
        assertNull(ReadToContinue.credit(600))
        assertNull(ReadToContinue.active)
    }

    @Test
    fun `clearing abandons the challenge`() {
        ReadToContinue.begin("com.instagram.android", minutes = 5)
        ReadToContinue.credit(60)
        ReadToContinue.clear()

        assertNull(ReadToContinue.active)
        assertNull("credit after clear must not complete anything", ReadToContinue.credit(600))
    }

    @Test
    fun `zero credit leaves progress untouched`() {
        ReadToContinue.begin("com.instagram.android", minutes = 5)
        ReadToContinue.credit(100)
        ReadToContinue.credit(0)

        assertEquals(200, ReadToContinue.active!!.remainingSeconds)
    }

    /**
     * The loophole this design exists to close: seconds only arrive from the
     * reader's lifecycle-driven timer, so time with the reader backgrounded
     * contributes nothing. Simulated here as "no credit calls happen".
     */
    @Test
    fun `time with the reader backgrounded contributes nothing`() {
        ReadToContinue.begin("com.instagram.android", minutes = 5)
        ReadToContinue.credit(60)          // read for a minute
        // ... user backgrounds the reader for an hour: no credit calls at all ...
        assertEquals(240, ReadToContinue.active!!.remainingSeconds)
        assertFalse(ReadToContinue.active!!.isComplete)
    }
}

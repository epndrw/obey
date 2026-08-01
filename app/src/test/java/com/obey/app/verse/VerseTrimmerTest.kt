package com.obey.app.verse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerseTrimmerTest {

    @Test
    fun `a short verse is returned untouched`() {
        val verse = "Jesus wept."
        assertEquals(verse, VerseTrimmer.trim(verse))
    }

    @Test
    fun `a verse exactly at the budget is untouched`() {
        val verse = "a".repeat(VerseTrimmer.DEFAULT_BUDGET)
        assertEquals(verse, VerseTrimmer.trim(verse))
    }

    @Test
    fun `it ends on a full stop with no ellipsis`() {
        // Two sentences; the first alone is a complete thought.
        val verse = "You therefore must endure hardship, as a good soldier of Christ Jesus. " +
            "No soldier on duty entangles himself in the affairs of life, that he may please " +
            "him who enrolled him as a soldier."

        val trimmed = VerseTrimmer.trim(verse)

        assertEquals(
            "You therefore must endure hardship, as a good soldier of Christ Jesus.",
            trimmed,
        )
        assertFalse("a complete sentence needs no ellipsis", trimmed.endsWith("…"))
    }

    @Test
    fun `it never cuts a word in half`() {
        val verse = "For God so loved the world, that he gave his one and only Son, that " +
            "whoever believes in him should not perish, but have eternal life everlasting " +
            "and abundant beyond all measure of human understanding."

        val trimmed = VerseTrimmer.trim(verse).removeSuffix("…").trim()

        // Whatever it ended on must be a whole word from the original.
        assertTrue(
            "trimmed text must be a clean prefix of the verse: '$trimmed'",
            verse.startsWith(trimmed),
        )
        val nextChar = verse.getOrNull(trimmed.length)
        assertTrue(
            "cut landed mid-word before '$nextChar'",
            nextChar == null || !nextChar.isLetter(),
        )
    }

    @Test
    fun `the reported mid-thought cut no longer happens`() {
        // The device showed: "...that he may please him who enro…"
        val verse = "You therefore must endure hardship, as a good soldier of Christ Jesus. " +
            "No soldier on duty entangles himself in the affairs of life, that he may " +
            "please him who enrolled him as a soldier."

        val trimmed = VerseTrimmer.trim(verse)

        assertFalse("must not strand a half word", trimmed.contains("enro…"))
        assertFalse(trimmed.contains("enro…"))
    }

    @Test
    fun `it falls back to a comma when there is no sentence end`() {
        val verse = "Trust in Yahweh with all your heart, and don't lean on your own " +
            "understanding, in all your ways acknowledge him, and he will make your paths " +
            "straight and your going out and coming in secure forever"

        val trimmed = VerseTrimmer.trim(verse)

        assertTrue("expected an ellipsis on a clause cut", trimmed.endsWith("…"))
        assertTrue(trimmed.length <= VerseTrimmer.DEFAULT_BUDGET + 1)
    }

    @Test
    fun `it never returns a uselessly short fragment`() {
        // A very early full stop must not win, or the user reads two words.
        val verse = "Rejoice. " + "and again I say rejoice for the Lord is near at hand and " +
            "his mercy endures to all generations of those who fear him and keep his ways"

        val trimmed = VerseTrimmer.trim(verse)

        assertTrue(
            "fragment too short: '$trimmed'",
            trimmed.length > VerseTrimmer.DEFAULT_BUDGET * 0.4,
        )
    }

    @Test
    fun `output never exceeds the budget by more than the ellipsis`() {
        val verse = "word ".repeat(300)
        val trimmed = VerseTrimmer.trim(verse)
        assertTrue(trimmed.length <= VerseTrimmer.DEFAULT_BUDGET + 1)
    }

    @Test
    fun `a custom budget is respected`() {
        val verse = "For God so loved the world, that he gave his one and only Son."
        val trimmed = VerseTrimmer.trim(verse, budget = 30)
        assertTrue(trimmed.length <= 31)
    }

    @Test
    fun `leading and trailing whitespace is cleaned up`() {
        assertEquals("Jesus wept.", VerseTrimmer.trim("   Jesus wept.   "))
    }
}

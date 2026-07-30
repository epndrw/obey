package com.obey.app.launcher.search

import com.obey.app.launcher.search.AppMatcher.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppMatcherTest {

    private data class TestApp(val label: String, val launches: Int = 0)

    private fun rank(query: String, vararg apps: TestApp): List<String> =
        AppMatcher.rank(
            candidates = apps.toList(),
            query = query,
            labelOf = { it.label },
            launchCountOf = { it.launches },
        ).map { it.label }

    // ---- tiers -------------------------------------------------------------

    @Test
    fun `tier 1 matches a label prefix`() {
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("Spotify", "spo"))
    }

    @Test
    fun `tier 2 matches a later word's prefix`() {
        assertEquals(Tier.WORD_PREFIX, AppMatcher.tierOf("Play Store", "sto"))
    }

    @Test
    fun `tier 3 matches a substring anywhere`() {
        assertEquals(Tier.SUBSTRING, AppMatcher.tierOf("Spotify", "tif"))
    }

    @Test
    fun `tier 4 matches initials`() {
        assertEquals(Tier.INITIALS, AppMatcher.tierOf("Play Store", "ps"))
    }

    @Test
    fun `tier 5 matches a subsequence`() {
        assertEquals(Tier.SUBSEQUENCE, AppMatcher.tierOf("Spotify", "spfy"))
    }

    @Test
    fun `no match returns null`() {
        assertNull(AppMatcher.tierOf("Spotify", "zzz"))
    }

    @Test
    fun `empty query never matches`() {
        assertNull(AppMatcher.tierOf("Spotify", ""))
        assertNull(AppMatcher.tierOf("Spotify", "   "))
    }

    // ---- diacritics --------------------------------------------------------

    @Test
    fun `czech accents are ignored when typing without them`() {
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("Česká spořitelna", "ceska"))
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("Škoda", "skoda"))
        assertEquals(Tier.WORD_PREFIX, AppMatcher.tierOf("Česká spořitelna", "sporitelna"))
    }

    @Test
    fun `ukrainian accented cyrillic is decomposed`() {
        // "й" is и + combining breve, so it normalises to "и".
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("Йосип", "иосип"))

        // "ї" is і + combining diaeresis, so it normalises to Ukrainian "і"
        // (NOT to "и" -- those are genuinely different letters).
        assertEquals("киів", AppMatcher.normalise("Київ"))
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("Київ", "киів"))
    }

    @Test
    fun `matching is case insensitive both ways`() {
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("spotify", "SPO"))
        assertEquals(Tier.PREFIX, AppMatcher.tierOf("SPOTIFY", "spo"))
    }

    // ---- ranking -----------------------------------------------------------

    @Test
    fun `better tiers rank above worse tiers`() {
        // One app per tier, deliberately fed in the wrong order.
        // Note "Whatsapp" does NOT contain "sp" as a substring (w-h-a-t-s-a-p-p),
        // it only matches as a subsequence -- which is exactly tier 5's job.
        val results = rank(
            "sp",
            TestApp("Whatsapp"),       // tier 5: subsequence
            TestApp("Samsung Pay"),    // tier 4: initials
            TestApp("Wisp"),           // tier 3: substring
            TestApp("Spotify"),        // tier 1: prefix
        )
        assertEquals(listOf("Spotify", "Wisp", "Samsung Pay", "Whatsapp"), results)
    }

    @Test
    fun `within a tier the most launched wins`() {
        val results = rank(
            "s",
            TestApp("Settings", launches = 2),
            TestApp("Spotify", launches = 99),
            TestApp("Slack", launches = 50),
        )
        assertEquals(listOf("Spotify", "Slack", "Settings"), results)
    }

    @Test
    fun `equal launch counts fall back to alphabetical`() {
        val results = rank(
            "s",
            TestApp("Spotify"),
            TestApp("Settings"),
            TestApp("Slack"),
        )
        assertEquals(listOf("Settings", "Slack", "Spotify"), results)
    }

    @Test
    fun `blank query yields nothing`() {
        assertTrue(rank("", TestApp("Spotify")).isEmpty())
    }

    // ---- the verification gate case ---------------------------------------

    @Test
    fun `typing sp surfaces Spotify when nothing else contains sp`() {
        val results = rank(
            "sp",
            TestApp("Spotify"),
            TestApp("Calculator"),
            TestApp("Clock"),
            TestApp("Camera"),
            TestApp("Gmail"),
        )
        assertEquals(listOf("Spotify"), results)
    }
}

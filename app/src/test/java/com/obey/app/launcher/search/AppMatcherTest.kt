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
    fun `initials do NOT match`() {
        // "sp" used to surface Samsung Pass. It is not what anyone means.
        assertNull(AppMatcher.tierOf("Samsung Pass", "sp"))
        assertNull(AppMatcher.tierOf("Play Store", "ps"))
    }

    @Test
    fun `subsequences do NOT match`() {
        // These are the exact false positives reported from the device.
        assertNull(AppMatcher.tierOf("WhatsApp", "sp"))
        assertNull(AppMatcher.tierOf("Shepherd", "sp"))
        assertNull(AppMatcher.tierOf("Knudge.me", "kee"))
        assertNull(AppMatcher.tierOf("Spotify", "spfy"))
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
        val results = rank(
            "sp",
            TestApp("Wisp"),           // tier 3: substring
            TestApp("Obey Spike"),     // tier 2: word prefix
            TestApp("Spotify"),        // tier 1: prefix
        )
        assertEquals(listOf("Spotify", "Obey Spike", "Wisp"), results)
    }

    // ---- the literal-match rules, from real device results ------------------

    @Test
    fun `searching sp returns only Spotify and Obey Spike`() {
        val results = rank(
            "sp",
            TestApp("Spotify"),
            TestApp("Obey Spike"),
            TestApp("Samsung Pass"),
            TestApp("Shepherd"),
            TestApp("WhatsApp"),
        )
        assertEquals(listOf("Spotify", "Obey Spike"), results)
    }

    @Test
    fun `searching kee returns only Keep`() {
        val results = rank(
            "kee",
            TestApp("Keep"),
            TestApp("Knudge.me"),
            TestApp("Mckinzie program"),
        )
        assertEquals(listOf("Keep"), results)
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

    @Test
    fun `a mid-word substring still matches`() {
        // Dropping the loose tiers must not break finding "Play Store" by "store".
        assertEquals(Tier.WORD_PREFIX, AppMatcher.tierOf("Play Store", "store"))
        assertEquals(Tier.SUBSTRING, AppMatcher.tierOf("Spotify", "otif"))
    }
}

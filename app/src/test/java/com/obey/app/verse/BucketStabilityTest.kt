package com.obey.app.verse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File
import java.time.ZoneId

/**
 * Regression test for a bug found on a real device, not by the unit suite.
 *
 * The home screen was showing a different verse on every glance: within one
 * rotation bucket each call re-selected, the cooldown filter excluded the verse
 * just recorded, so a different one came back -- and got recorded too. Five
 * verses were consumed in five minutes, quietly draining the 14-day pool.
 *
 * The seeded RNG alone cannot prevent this: it is deterministic given the same
 * inputs, but the history it filters against changes after every showing. The
 * fix is that the repository re-shows the already-recorded verse inside a
 * bucket instead of selecting again; these tests pin the underlying behaviour
 * the fix depends on.
 */
class BucketStabilityTest {

    private val zone: ZoneId = ZoneId.of("UTC")
    // 2026-01-01T09:00:00Z. Deliberately daytime: rotation is frozen between
    // midnight and 06:00, so a fixture starting at midnight would test the
    // night hold instead of the rotation window. NightHoldTest covers that.
    private val start = 1_767_225_600_000L + 9 * 3_600_000L
    private val hour = 3_600_000L

    private val corpus: List<CorpusVerse> by lazy {
        val file = listOf(
            "src/main/assets/verses/corpus.json",
            "app/src/main/assets/verses/corpus.json",
        ).map(::File).first { it.exists() }
        CorpusParser.parse(file.readText())
    }

    private val settings = VerseSettings(
        rotation = RotationInterval.EVERY_3_HOURS,
        struggleTags = listOf(
            StruggleTags.ANXIETY_AND_FEAR,
            StruggleTags.DOUBT,
            StruggleTags.DISCOURAGEMENT,
        ),
    )

    @Test
    fun `repeated selection with unchanged history is stable inside a bucket`() {
        val selector = VerseSelector(corpus, zone)
        val history = emptyList<VerseShown>()

        val ids = (0 until 20).map {
            selector.select(start + it * 60_000L, VerseSurface.HOME, settings, history)
                ?.verse?.verseId
        }
        assertEquals("selection must not vary inside a bucket", 1, ids.toSet().size)
    }

    /**
     * Reproduces the device failure: record every showing and re-select, and the
     * verse changes each time even though the bucket has not.
     */
    @Test
    fun `re-selecting after recording DOES churn - which is why the repository must not`() {
        val selector = VerseSelector(corpus, zone)
        val history = mutableListOf<VerseShown>()

        val ids = (0 until 5).map {
            val now = start + it * 60_000L
            val selection = selector.select(now, VerseSurface.HOME, settings, history)!!
            history += VerseShown(selection.verse.verseId, now, VerseSurface.HOME)
            selection.verse.verseId
        }

        assertEquals(
            "this churn is the bug the repository guards against",
            5, ids.toSet().size,
        )
    }

    @Test
    fun `the bucket ordinal only advances when the rotation window does`() {
        val selector = VerseSelector(corpus, zone)
        val first = selector.bucketOrdinal(start, RotationInterval.EVERY_3_HOURS)

        // Anywhere inside the 3-hour window is the same bucket.
        for (minutes in listOf(1L, 59L, 119L, 179L)) {
            assertEquals(
                first,
                selector.bucketOrdinal(start + minutes * 60_000L, RotationInterval.EVERY_3_HOURS),
            )
        }
        // Crossing it is a new one.
        assertNotEquals(
            first,
            selector.bucketOrdinal(start + 3 * hour, RotationInterval.EVERY_3_HOURS),
        )
    }

    @Test
    fun `a fresh bucket does move on from the previous verse`() {
        val selector = VerseSelector(corpus, zone)
        val history = mutableListOf<VerseShown>()

        val first = selector.select(start, VerseSurface.HOME, settings, history)!!
        history += VerseShown(first.verse.verseId, start, VerseSurface.HOME)

        val next = selector.select(start + 3 * hour, VerseSurface.HOME, settings, history)!!
        assertNotEquals(first.verse.verseId, next.verse.verseId)
    }
}

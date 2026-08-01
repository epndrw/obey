package com.obey.app.verse

import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * Chooses which verse to show.
 *
 * Pure Kotlin with no Android dependencies: time, randomness and history all
 * arrive as parameters, so the whole thing is unit testable.
 *
 * Selection is deterministic within a rotation bucket. The RNG is seeded from
 * (year, dayOfYear, hourBucket), so every call inside the same bucket returns
 * the same verse even across process restarts -- the home screen doesn't shuffle
 * just because the launcher was killed.
 */
class VerseSelector(
    private val corpus: List<CorpusVerse>,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {

    private val byPool: Map<VersePool, List<CorpusVerse>> = corpus.groupBy { it.pool }

    /**
     * @param history every recorded showing; the selector filters it itself.
     * @return null only when the corpus is completely empty.
     */
    fun select(
        nowMillis: Long,
        surface: VerseSurface,
        settings: VerseSettings,
        history: List<VerseShown>,
    ): VerseSelection? {
        if (corpus.isEmpty()) return null

        val bucket = bucketOrdinal(nowMillis, settings.rotation)
        val random = Random(seedFor(nowMillis, settings.rotation))

        // Cooldown applies across all surfaces unless the user opted into
        // per-surface, in which case only this surface's own history counts.
        val relevantHistory =
            if (settings.perSurfaceCooldown) history.filter { it.surface == surface }
            else history

        val lastShownAt: Map<String, Long> =
            relevantHistory.groupBy { it.verseId }
                .mapValues { (_, shows) -> shows.maxOf { it.shownAt } }

        // (e) fallback chain: full cooldown -> 7 days -> none.
        val attempts = listOf(
            settings.cooldown.days to VerseSelection.Relaxation.NONE,
            RELAXED_COOLDOWN_DAYS to VerseSelection.Relaxation.COOLDOWN_7,
            0 to VerseSelection.Relaxation.COOLDOWN_NONE,
        ).distinctBy { it.first }

        for ((cooldownDays, relaxation) in attempts) {
            val cutoff = nowMillis - cooldownDays * MILLIS_PER_DAY
            val eligible = corpus.filter { (lastShownAt[it.verseId] ?: Long.MIN_VALUE) < cutoff }
            if (eligible.isEmpty()) continue

            val selection = pickFrom(
                eligible = eligible,
                lastShownAt = lastShownAt,
                settings = settings,
                bucket = bucket,
                random = random,
                baseRelaxation = relaxation,
            )
            if (selection != null) return selection
        }

        // Corpus smaller than any cooldown could accommodate: show anything.
        val verse = corpus[random.nextInt(corpus.size)]
        return VerseSelection(verse, verse.pool, null, VerseSelection.Relaxation.COOLDOWN_NONE)
    }

    private fun pickFrom(
        eligible: List<CorpusVerse>,
        lastShownAt: Map<String, Long>,
        settings: VerseSettings,
        bucket: Long,
        random: Random,
        baseRelaxation: VerseSelection.Relaxation,
    ): VerseSelection? {
        val weights = settings.weights.normalised()

        // (b) weighted pool choice, then (e) walk remaining pools by descending
        // weight if the chosen one has nothing eligible.
        val firstChoice = weightedPool(weights, random)
        val order = listOf(firstChoice) +
            VersePool.entries
                .filter { it != firstChoice }
                .sortedByDescending { weights[it] }

        for ((index, pool) in order.withIndex()) {
            val relaxation =
                if (index == 0) baseRelaxation
                else maxOf(baseRelaxation, VerseSelection.Relaxation.POOL_FALLBACK)

            val poolVerses = eligible.filter { it.pool == pool }
            if (poolVerses.isEmpty()) continue

            if (pool == VersePool.STRUGGLE && settings.struggleTags.isNotEmpty()) {
                val tagged = pickStruggle(poolVerses, settings.struggleTags, bucket)
                if (tagged != null) {
                    val (candidates, tag) = tagged
                    val verse = leastRecentlyShown(candidates, lastShownAt, random)
                    return VerseSelection(verse, pool, tag, relaxation)
                }
                // No verse for any of their tags; fall through to other pools.
                continue
            }

            val verse = leastRecentlyShown(poolVerses, lastShownAt, random)
            return VerseSelection(verse, pool, null, relaxation)
        }
        return null
    }

    /**
     * (c) Rotate across the user's tags, weighted by the order they chose them.
     *
     * The first struggle gets the most turns and the last the fewest, because
     * the order someone taps them in is a statement about what they are
     * actually carrying. Equal round-robin ignored that entirely.
     *
     * The bucket ordinal picks whose turn it is, so selection stays
     * deterministic inside a rotation window.
     */
    private fun pickStruggle(
        poolVerses: List<CorpusVerse>,
        tags: List<String>,
        bucket: Long,
    ): Pair<List<CorpusVerse>, String>? {
        if (tags.isEmpty()) return null

        val order = rotationOrder(tags.size)
        val startIndex = order[(bucket.mod(order.size.toLong())).toInt()]

        // Whoever's turn it is goes first; the rest are tried in priority order
        // so a tag with nothing eligible falls back to the next most important.
        val attempts = listOf(startIndex) + tags.indices.filter { it != startIndex }
        for (index in attempts) {
            val tag = tags[index]
            val candidates = poolVerses.filter { tag in it.tags }
            if (candidates.isNotEmpty()) return candidates to tag
        }
        return null
    }

    /**
     * (d) Take the least-recently-shown 20% and pick randomly inside it.
     *
     * Never-shown verses sort first. The window keeps selection feeling fresh
     * without being mechanically round-robin through the whole corpus.
     */
    private fun leastRecentlyShown(
        candidates: List<CorpusVerse>,
        lastShownAt: Map<String, Long>,
        random: Random,
    ): CorpusVerse {
        val sorted = candidates.sortedWith(
            compareBy<CorpusVerse> { lastShownAt[it.verseId] ?: Long.MIN_VALUE }
                .thenByDescending { it.weight }
                .thenBy { it.verseId },
        )
        val windowSize = maxOf(1, (sorted.size * FRESH_WINDOW).toInt())
        return sorted[random.nextInt(minOf(windowSize, sorted.size))]
    }

    private fun weightedPool(weights: PoolWeights, random: Random): VersePool {
        val roll = random.nextDouble()
        var cumulative = 0.0
        for (pool in VersePool.entries) {
            cumulative += weights[pool]
            if (roll < cumulative) return pool
        }
        return VersePool.STRUGGLE
    }

    /**
     * The sequence of turns across [tagCount] tags, weighted by priority.
     *
     * The first tag gets `tagCount` turns, the second one fewer, down to a
     * single turn for the last. Turns are spread across the cycle rather than
     * clumped, so the top priority comes round most often without ever
     * appearing several buckets in a row.
     */
    internal fun rotationOrder(tagCount: Int): List<Int> {
        if (tagCount <= 0) return emptyList()
        val slots = mutableListOf<Pair<Double, Int>>()
        for (index in 0 until tagCount) {
            val turns = tagCount - index
            for (turn in 0 until turns) slots += ((turn + 0.5) / turns) to index
        }
        return slots.sortedWith(compareBy({ it.first }, { it.second })).map { it.second }
    }

    /** Stable ordinal for the current rotation bucket. */
    fun bucketOrdinal(nowMillis: Long, rotation: RotationInterval): Long {
        val time = effectiveTime(nowMillis)
        val bucketsPerDay = 24 / rotation.hours
        return time.toLocalDate().toEpochDay() * bucketsPerDay + (time.hour / rotation.hours)
    }

    /**
     * Seed derived from (year, dayOfYear, hourBucket) as specified, so the same
     * bucket always yields the same verse.
     */
    private fun seedFor(nowMillis: Long, rotation: RotationInterval): Long {
        val time = effectiveTime(nowMillis)
        val hourBucket = time.hour / rotation.hours
        return (time.year * 1_000L + time.dayOfYear) * 100L + hourBucket
    }

    /**
     * The clock the rotation actually runs on: frozen overnight.
     *
     * Between midnight and [NIGHT_ENDS_HOUR] the verse holds at whatever was
     * showing late the previous evening. On an hourly rotation the alternative
     * is burning six verses while the phone sits face-down on a bedside table,
     * which drains the cooldown pool and means nobody ever reads them.
     *
     * Applied to the seed as well as the ordinal: the repository compares
     * ordinals to decide whether to record a new showing, so if the two used
     * different clocks it would log a fresh verse every night without the
     * screen ever changing.
     */
    private fun effectiveTime(nowMillis: Long): ZonedDateTime {
        val time = Instant.ofEpochMilli(nowMillis).atZone(zone)
        if (time.hour >= NIGHT_ENDS_HOUR) return time
        return time.minusDays(1).withHour(LAST_EVENING_HOUR)
    }

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        const val RELAXED_COOLDOWN_DAYS = 7
        const val FRESH_WINDOW = 0.20

        /** Rotation resumes at 06:00 local time. */
        const val NIGHT_ENDS_HOUR = 6
        const val LAST_EVENING_HOUR = 23
    }
}

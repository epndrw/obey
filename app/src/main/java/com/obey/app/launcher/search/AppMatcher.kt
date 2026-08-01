package com.obey.app.launcher.search

import java.text.Normalizer

/**
 * Niagara-style app search.
 *
 * Pure Kotlin with no Android dependencies so it can be unit tested on the JVM.
 */
object AppMatcher {

    /**
     * Match quality, best first. Ordinal order IS the ranking, so don't reorder
     * these without meaning to.
     *
     * Deliberately LITERAL only. Initials ("sp" -> Samsung Pass) and subsequence
     * ("sp" -> WhatsApp, Shepherd) matching were tried and removed: they buried
     * the obvious answer under coincidences, so typing "kee" returned Knudge me
     * and typing "sp" returned three apps the user was plainly not looking for.
     * Every tier below requires the query to appear in the label verbatim.
     */
    enum class Tier {
        /** "spo" -> "Spotify" */
        PREFIX,

        /** "sto" -> "Play Store", "spi" -> "Obey Spike" */
        WORD_PREFIX,

        /** "tif" -> "Spotify" */
        SUBSTRING,
    }

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val WORD_SEPARATORS = Regex("[\\s\\-_/&.,:]+")

    /**
     * Lowercase and strip diacritics.
     *
     * NFD splits an accented character into base + combining mark, so removing
     * the marks leaves the bare letter. This is what makes Czech and Ukrainian
     * app names findable when typed without accents: "Č" -> "c", and on the
     * Cyrillic side "й" -> "и", "ї" -> "і".
     */
    fun normalise(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase()

    /** @return the best tier this label matches at, or null for no match. */
    fun tierOf(label: String, query: String): Tier? {
        val normalisedQuery = normalise(query)
        if (normalisedQuery.isEmpty()) return null

        val normalisedLabel = normalise(label)
        if (normalisedLabel.isEmpty()) return null

        if (normalisedLabel.startsWith(normalisedQuery)) return Tier.PREFIX

        val words = normalisedLabel.split(WORD_SEPARATORS).filter { it.isNotEmpty() }
        if (words.any { it.startsWith(normalisedQuery) }) return Tier.WORD_PREFIX

        if (normalisedLabel.contains(normalisedQuery)) return Tier.SUBSTRING

        return null
    }

    /**
     * Rank [candidates] against [query]: by tier, then most-launched, then
     * alphabetically so the order is stable.
     */
    fun <T> rank(
        candidates: List<T>,
        query: String,
        labelOf: (T) -> String,
        launchCountOf: (T) -> Int,
    ): List<T> {
        if (query.isBlank()) return emptyList()

        return candidates
            .mapNotNull { candidate ->
                tierOf(labelOf(candidate), query)?.let { tier -> candidate to tier }
            }
            .sortedWith(
                compareBy<Pair<T, Tier>> { it.second.ordinal }
                    .thenByDescending { launchCountOf(it.first) }
                    .thenBy { normalise(labelOf(it.first)) },
            )
            .map { it.first }
    }
}

package com.obey.app.verse

/**
 * Shortens a verse so it fits the home screen without cutting mid-thought.
 *
 * Plain `maxLines` + ellipsis cuts wherever the line happens to break, which
 * strands things like "that he may please him who enro…". This instead ends at
 * a real boundary, preferring the strongest one available:
 *
 *   1. a sentence end (. ! ?)
 *   2. a clause end (; :)
 *   3. a comma
 *
 * and only falls back to a word boundary if the verse has no punctuation at all
 * inside the budget. The ellipsis is only added when something was actually
 * dropped, so short verses stay untouched.
 *
 * Pure Kotlin so the boundary rules are unit tested rather than eyeballed.
 */
object VerseTrimmer {

    /**
     * Four lines at 17sp on a 1080px-wide phone.
     *
     * Measured from the device rather than guessed: the reported "…who enro…"
     * cut happened at roughly 160 characters, so the budget has to sit just
     * under that or the trimmer never engages and maxLines does the cutting.
     */
    const val DEFAULT_BUDGET = 155

    /**
     * Never return a fragment shorter than this share of the budget: cutting
     * "For God so loved the world," down to "For God" would be worse than
     * showing a slightly longer line. Set low enough that a genuinely short
     * first sentence still wins over a mid-clause comma.
     */
    private const val MIN_USEFUL_FRACTION = 0.35

    private val SENTENCE_ENDS = charArrayOf('.', '!', '?')
    private val CLAUSE_ENDS = charArrayOf(';', ':')

    fun trim(text: String, budget: Int = DEFAULT_BUDGET): String {
        val normalised = text.trim()
        if (normalised.length <= budget) return normalised

        val window = normalised.take(budget)
        val minimum = (budget * MIN_USEFUL_FRACTION).toInt()

        sentenceBoundary(window, minimum)?.let { return normalised.take(it).trim() }
        clauseBoundary(window, minimum)?.let { return normalised.take(it).trim() + "…" }
        commaBoundary(window, minimum)?.let { return normalised.take(it).trim() + "…" }

        // No punctuation to lean on: at least never split a word in half.
        val lastSpace = window.lastIndexOf(' ')
        val cut = if (lastSpace >= minimum) lastSpace else budget
        return normalised.take(cut).trim() + "…"
    }

    /**
     * A full stop is the only boundary that needs no ellipsis: the result reads
     * as a complete sentence, which is what the verse actually said.
     */
    private fun sentenceBoundary(window: String, minimum: Int): Int? {
        val index = window.indexOfLastAny(SENTENCE_ENDS)
        // A trailing "." on an abbreviation would be a false boundary, but verse
        // text has none, so the simple rule holds.
        return if (index >= minimum) index + 1 else null
    }

    private fun clauseBoundary(window: String, minimum: Int): Int? {
        val index = window.indexOfLastAny(CLAUSE_ENDS)
        return if (index >= minimum) index else null
    }

    private fun commaBoundary(window: String, minimum: Int): Int? {
        val index = window.lastIndexOf(',')
        return if (index >= minimum) index else null
    }

    private fun String.indexOfLastAny(chars: CharArray): Int {
        for (index in lastIndex downTo 0) {
            if (this[index] in chars) return index
        }
        return -1
    }
}

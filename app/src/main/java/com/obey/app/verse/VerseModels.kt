package com.obey.app.verse

/** Which curated pool a verse belongs to. */
enum class VersePool { STRUGGLE, POPULAR, CORE }

/** Where a verse was shown. Cooldown is global across these by default. */
enum class VerseSurface { HOME, NOTIFICATION, OVERLAY }

/** The 14 onboarding struggle options. Ids match the corpus tags exactly. */
object StruggleTags {
    const val LUST_AND_PURITY = "lust_and_purity"
    const val ANXIETY_AND_FEAR = "anxiety_and_fear"
    const val ANGER = "anger"
    const val LONELINESS = "loneliness"
    const val DOUBT = "doubt"
    const val PRIDE = "pride"
    const val LAZINESS_AND_DISCIPLINE = "laziness_and_discipline"
    const val COMPARISON_AND_ENVY = "comparison_and_envy"
    const val ADDICTION = "addiction"
    const val BITTERNESS_AND_FORGIVENESS = "bitterness_and_forgiveness"
    const val GRIEF = "grief"
    const val MONEY_AND_GREED = "money_and_greed"
    const val IDENTITY_AND_PURPOSE = "identity_and_purpose"
    const val DISCOURAGEMENT = "discouragement"

    /** Display order in onboarding. */
    val ALL = listOf(
        ANXIETY_AND_FEAR, LUST_AND_PURITY, ANGER, LONELINESS, DOUBT, PRIDE,
        LAZINESS_AND_DISCIPLINE, COMPARISON_AND_ENVY, ADDICTION,
        BITTERNESS_AND_FORGIVENESS, GRIEF, MONEY_AND_GREED,
        IDENTITY_AND_PURPOSE, DISCOURAGEMENT,
    )

    /** Fewer than two and the rotation has nothing to alternate between. */
    const val MIN_SELECTION = 2

    /** Beyond seven, the lowest priority would come round barely ever. */
    const val MAX_SELECTION = 7
}

/** One curated corpus entry. A reference plus metadata; the text lives in bible.db. */
data class CorpusVerse(
    val verseId: String,
    val book: String,
    val bookNumber: Int,
    val chapter: Int,
    val verseStart: Int,
    val verseEnd: Int,
    val pool: VersePool,
    val tags: List<String>,
    val weight: Double = 1.0,
) {
    /** Human reference, e.g. "Philippians 4:6-7" once the book name is resolved. */
    fun reference(bookName: String): String =
        if (verseStart == verseEnd) "$bookName $chapter:$verseStart"
        else "$bookName $chapter:$verseStart-$verseEnd"
}

/** A row of verse_history. */
data class VerseShown(
    val verseId: String,
    val shownAt: Long,
    val surface: VerseSurface,
)

/**
 * Pool weights. Always renormalised to sum to 1.0 so the sliders in settings
 * can't produce a distribution that doesn't add up.
 */
data class PoolWeights(
    val struggle: Double = DEFAULT_STRUGGLE,
    val popular: Double = DEFAULT_POPULAR,
    val core: Double = DEFAULT_CORE,
) {
    fun normalised(): PoolWeights {
        val total = struggle + popular + core
        if (total <= 0.0) return PoolWeights()
        return PoolWeights(struggle / total, popular / total, core / total)
    }

    operator fun get(pool: VersePool): Double = when (pool) {
        VersePool.STRUGGLE -> struggle
        VersePool.POPULAR -> popular
        VersePool.CORE -> core
    }

    companion object {
        const val DEFAULT_STRUGGLE = 0.55
        const val DEFAULT_POPULAR = 0.25
        const val DEFAULT_CORE = 0.20
    }
}

/** How often the verse changes. */
enum class RotationInterval(val hours: Int) {
    HOURLY(1),
    EVERY_3_HOURS(3),
    EVERY_6_HOURS(6),
    DAILY(24);

    companion object {
        val DEFAULT = HOURLY

        fun fromHours(hours: Int): RotationInterval =
            entries.firstOrNull { it.hours == hours } ?: DEFAULT
    }
}

enum class CooldownWindow(val days: Int) {
    SEVEN(7),
    FOURTEEN(14),
    TWENTY_ONE(21);

    companion object {
        val DEFAULT = FOURTEEN

        fun fromDays(days: Int): CooldownWindow =
            entries.firstOrNull { it.days == days } ?: DEFAULT
    }
}

/** Everything the selector needs that the user can change. */
data class VerseSettings(
    val weights: PoolWeights = PoolWeights(),
    val cooldown: CooldownWindow = CooldownWindow.DEFAULT,
    val rotation: RotationInterval = RotationInterval.DEFAULT,
    /** When true a verse may repeat on a different surface within the cooldown. */
    val perSurfaceCooldown: Boolean = false,
    /** The user's three struggles, highest priority first. */
    val struggleTags: List<String> = emptyList(),
)

/** Result of a selection, including why the fallback chain fired. */
data class VerseSelection(
    val verse: CorpusVerse,
    val pool: VersePool,
    val tag: String?,
    val relaxation: Relaxation,
) {
    enum class Relaxation {
        /** Normal path: full cooldown honoured. */
        NONE,

        /** Requested pool was empty, so another pool supplied the verse. */
        POOL_FALLBACK,

        /** Every pool exhausted; cooldown shortened to 7 days. */
        COOLDOWN_7,

        /** Corpus too small for the settings; cooldown dropped entirely. */
        COOLDOWN_NONE,
    }
}

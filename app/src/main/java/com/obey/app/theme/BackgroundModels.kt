package com.obey.app.theme

import androidx.compose.ui.graphics.Color

/**
 * Theme families.
 *
 * PURE is the default and stays that way: the reference design is bare white,
 * and it is the strongest look. Images are opt-in.
 */
enum class ThemeFamily {
    PURE,
    NATURE_PHOTO,
    NATURE_ILLUSTRATED,
    MINIMAL_GRAPHIC;

    val assetFolder: String?
        get() = when (this) {
            NATURE_PHOTO -> "nature_photo"
            NATURE_ILLUSTRATED -> "nature_illustrated"
            PURE, MINIMAL_GRAPHIC -> null
        }

    companion object {
        val DEFAULT = PURE

        fun fromName(name: String?): ThemeFamily =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** Whether the background changes each day or stays put. */
enum class BackgroundMode {
    DAILY,
    FIXED;

    companion object {
        val DEFAULT = DAILY

        fun fromName(name: String?): BackgroundMode =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** What actually gets painted behind the launcher. */
sealed interface BackgroundSource {

    /** No image: flat theme background. */
    data object Pure : BackgroundSource

    /** A bundled photo/illustration. [slug] resolves to assets/backgrounds/…. */
    data class Asset(
        val family: ThemeFamily,
        val slug: String,
        val width: Int,
    ) : BackgroundSource {
        val path: String get() = "backgrounds/${family.assetFolder}/${slug}_$width.jpg"

        /** Cache identity: the exact file, so re-analysis is never needed. */
        val key: String get() = path
    }

    /**
     * A procedurally drawn gradient.
     *
     * MINIMAL_GRAPHIC is generated rather than bundled: gradients as code are
     * resolution-independent, never band from JPEG compression, cost no bytes,
     * and carry no licence question at all.
     */
    data class Gradient(
        val id: String,
        val top: Color,
        val bottom: Color,
    ) : BackgroundSource {
        val key: String get() = "gradient/$id"
    }
}

/** The bundled procedural compositions for MINIMAL_GRAPHIC. */
object MinimalGraphics {
    val ALL: List<BackgroundSource.Gradient> = listOf(
        BackgroundSource.Gradient("dawn", Color(0xFFF6E7D8), Color(0xFFE8C4A0)),
        BackgroundSource.Gradient("paper", Color(0xFFFFFFFF), Color(0xFFEDEAE4)),
        BackgroundSource.Gradient("slate", Color(0xFF2B3038), Color(0xFF12151A)),
        BackgroundSource.Gradient("ink", Color(0xFF14161A), Color(0xFF000000)),
        BackgroundSource.Gradient("mist", Color(0xFFDCE3E8), Color(0xFFB6C2CC)),
        BackgroundSource.Gradient("clay", Color(0xFFE4D3C4), Color(0xFFC2A387)),
        BackgroundSource.Gradient("moss", Color(0xFFD8DFD2), Color(0xFF9AAA90)),
        BackgroundSource.Gradient("dusk", Color(0xFF4A4658), Color(0xFF1E1C28)),
        BackgroundSource.Gradient("sand", Color(0xFFF2EADF), Color(0xFFD9C9B4)),
        BackgroundSource.Gradient("deep", Color(0xFF1B2A33), Color(0xFF0A1218)),
    )
}

/**
 * The rectangle the verse occupies, in fractions of the screen.
 *
 * Legibility is sampled over THIS region only -- a bright sky at the top of a
 * photo says nothing useful about text sitting in a dark foreground at the
 * bottom.
 */
data class NormalisedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    /** Stable, low-cardinality cache key: 2dp is finer than we ever need. */
    fun cacheKey(): String = "%.2f,%.2f,%.2f,%.2f".format(left, top, right, bottom)

    companion object {
        /** The reserved bottom third, inset by the 32dp horizontal margins. */
        val VERSE_BAND = NormalisedRect(0.06f, 0.66f, 0.94f, 1.0f)
    }
}

package com.obey.app.theme.legibility

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** Which of the two text tones to draw. */
enum class TextTone { DARK, LIGHT }

/** Luminance statistics sampled from the region the text will actually occupy. */
data class LuminanceSample(
    /** Mean WCAG relative luminance, 0..1. */
    val mean: Double,
    /** Variance of relative luminance. High means a busy background. */
    val variance: Double,
) {
    val standardDeviation: Double get() = sqrt(variance.coerceAtLeast(0.0))
}

/** What to draw behind and as the text so it stays readable. */
data class LegibilityPlan(
    val tone: TextTone,
    /** 0f..[MAX_SCRIM_ALPHA]; a vertical gradient scrim behind the text band. */
    val scrimAlpha: Float,
    /** 0f, or [BLUR_RADIUS_DP] when the background is busy and blur is available. */
    val blurRadiusDp: Float,
    /** Final WCAG ratio achieved after the scrim. */
    val contrastRatio: Double,
) {
    val passesWcag: Boolean get() = contrastRatio >= TextLegibility.TARGET_CONTRAST

    /**
     * Whether text needs a contrasting halo behind it.
     *
     * Only over an image. On a flat background the halo is pure blur with
     * nothing to separate the text from, and it reads as a smudge.
     */
    val needsHalo: Boolean get() = scrimAlpha > 0f || blurRadiusDp > 0f

    companion object {
        const val MAX_SCRIM_ALPHA = 0.85f
        const val BLUR_RADIUS_DP = 12f

        /**
         * The flat-background plan: white on black, nothing to compute.
         *
         * The single definition of it. It used to be written out by hand in
         * both the analyzer and the home ViewModel, so switching PURE from
         * white to black fixed one copy and left the other painting black text
         * on a black screen.
         */
        val FOR_PURE = LegibilityPlan(
            tone = TextTone.LIGHT,
            scrimAlpha = 0f,
            blurRadiusDp = 0f,
            contrastRatio = TextLegibility.contrastRatio(
                TextLegibility.relativeLuminance(0xFF, 0xFF, 0xFF),
                TextLegibility.relativeLuminance(0x0A, 0x0A, 0x0A),
            ),
        )
    }
}

/**
 * Decides text colour, scrim and blur so a verse is never illegible over an image.
 *
 * Pure maths, no Android types, so every branch is unit testable. The sampling
 * that feeds it lives in BackgroundAnalyzer.
 *
 * Compositing is done in sRGB (which is how the GPU blends) and contrast is
 * computed in linear light (which is what WCAG defines), so the two conversions
 * below are load-bearing rather than decorative.
 */
object TextLegibility {

    const val TARGET_CONTRAST = 4.5

    /** Above this mean, prefer dark text; below [LIGHT_TEXT_BELOW], prefer light. */
    const val DARK_TEXT_ABOVE = 0.60
    const val LIGHT_TEXT_BELOW = 0.40

    /** std dev ~0.15 of relative luminance: visibly busy rather than flat. */
    const val BUSY_VARIANCE = 0.0225

    private const val SCRIM_STEP = 0.05f

    /** #0A0A0A and #FFFFFF, the only two text colours in the design. */
    private val DARK_TEXT_LUMINANCE = relativeLuminance(0x0A, 0x0A, 0x0A)
    private val LIGHT_TEXT_LUMINANCE = relativeLuminance(0xFF, 0xFF, 0xFF)

    /** WCAG 2.x relative luminance for an 8-bit sRGB triple. */
    fun relativeLuminance(red: Int, green: Int, blue: Int): Double {
        fun channel(value: Int): Double {
            val s = value / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(red) + 0.7152 * channel(green) + 0.0722 * channel(blue)
    }

    /** WCAG contrast ratio between two relative luminances. */
    fun contrastRatio(first: Double, second: Double): Double {
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** Linear luminance -> the sRGB grey with that luminance. */
    private fun srgbForLuminance(luminance: Double): Double {
        val clamped = luminance.coerceIn(0.0, 1.0)
        return if (clamped <= 0.0031308) clamped * 12.92
        else 1.055 * clamped.pow(1 / 2.4) - 0.055
    }

    /** sRGB grey -> its linear luminance. */
    private fun luminanceForSrgb(srgb: Double): Double {
        val clamped = srgb.coerceIn(0.0, 1.0)
        return if (clamped <= 0.03928) clamped / 12.92 else ((clamped + 0.055) / 1.055).pow(2.4)
    }

    /**
     * Alpha-composite a flat scrim over a background of known mean luminance.
     * Blending happens in sRGB because that is what the renderer does.
     */
    fun compositeLuminance(
        backgroundLuminance: Double,
        scrimLuminance: Double,
        alpha: Float,
    ): Double {
        val background = srgbForLuminance(backgroundLuminance)
        val scrim = srgbForLuminance(scrimLuminance)
        return luminanceForSrgb(alpha * scrim + (1 - alpha) * background)
    }

    /**
     * Build the plan for one sampled region.
     *
     * @param blurSupported RenderEffect blur is API 31+; below that a busy
     *   background gets a heavier scrim instead, since there is no cheap blur.
     */
    fun plan(sample: LuminanceSample, blurSupported: Boolean): LegibilityPlan {
        val tone = chooseTone(sample.mean)
        val textLuminance =
            if (tone == TextTone.DARK) DARK_TEXT_LUMINANCE else LIGHT_TEXT_LUMINANCE
        // A dark scrim under light text, a light scrim under dark text.
        val scrimLuminance = if (tone == TextTone.DARK) 1.0 else 0.0

        val busy = sample.variance >= BUSY_VARIANCE
        val blurRadius = if (busy && blurSupported) LegibilityPlan.BLUR_RADIUS_DP else 0f

        // Two independent reasons to start with a scrim floor: an ambiguous
        // midtone, and a busy background. They can both apply at once, so take
        // the stronger -- a `when` here would let the midtone case silently mask
        // the heavier busy case.
        //
        // A busy background gets a scrim floor even when blur IS available:
        // legibility must never depend on an effect that only exists on API 31+
        // and that the compositor is free to drop. Blur is a refinement on top.
        val midtoneFloor =
            if (sample.mean in LIGHT_TEXT_BELOW..DARK_TEXT_ABOVE) MIDTONE_SCRIM_FLOOR else 0f
        val busyFloor = when {
            !busy -> 0f
            blurSupported -> BUSY_SCRIM_FLOOR
            else -> UNBLURRED_BUSY_SCRIM_FLOOR
        }
        var alpha = maxOf(midtoneFloor, busyFloor)

        var ratio = contrastRatio(
            textLuminance,
            compositeLuminance(sample.mean, scrimLuminance, alpha),
        )

        // Escalate in 0.05 steps until WCAG AA passes or we run out of room.
        while (ratio < TARGET_CONTRAST && alpha < LegibilityPlan.MAX_SCRIM_ALPHA) {
            alpha = (alpha + SCRIM_STEP).coerceAtMost(LegibilityPlan.MAX_SCRIM_ALPHA)
            ratio = contrastRatio(
                textLuminance,
                compositeLuminance(sample.mean, scrimLuminance, alpha),
            )
        }

        return LegibilityPlan(
            tone = tone,
            scrimAlpha = alpha,
            blurRadiusDp = blurRadius,
            contrastRatio = ratio,
        )
    }

    /**
     * Bright backgrounds take dark text, dark backgrounds take light text, and in
     * the ambiguous middle we pick whichever end the mean is closer to.
     */
    private fun chooseTone(mean: Double): TextTone = when {
        mean > DARK_TEXT_ABOVE -> TextTone.DARK
        mean < LIGHT_TEXT_BELOW -> TextTone.LIGHT
        abs(mean - 1.0) <= abs(mean - 0.0) -> TextTone.DARK
        else -> TextTone.LIGHT
    }

    private const val MIDTONE_SCRIM_FLOOR = 0.25f
    private const val BUSY_SCRIM_FLOOR = 0.20f
    private const val UNBLURRED_BUSY_SCRIM_FLOOR = 0.35f
}

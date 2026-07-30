package com.obey.app.theme.legibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLegibilityTest {

    private fun sample(mean: Double, variance: Double = 0.0) =
        LuminanceSample(mean, variance)

    // ---- WCAG primitives ---------------------------------------------------

    @Test
    fun `relative luminance matches the WCAG reference points`() {
        assertEquals(0.0, TextLegibility.relativeLuminance(0, 0, 0), 1e-9)
        assertEquals(1.0, TextLegibility.relativeLuminance(255, 255, 255), 1e-9)
        // Mid grey #808080 is ~0.2159 in linear light, not 0.5.
        assertEquals(0.2159, TextLegibility.relativeLuminance(128, 128, 128), 1e-3)
    }

    @Test
    fun `black on white is the canonical 21 to 1`() {
        assertEquals(21.0, TextLegibility.contrastRatio(0.0, 1.0), 1e-6)
    }

    @Test
    fun `contrast ratio is symmetric`() {
        assertEquals(
            TextLegibility.contrastRatio(0.13, 0.72),
            TextLegibility.contrastRatio(0.72, 0.13),
            1e-12,
        )
    }

    // ---- tone selection ----------------------------------------------------

    @Test
    fun `bright backgrounds take dark text`() {
        assertEquals(TextTone.DARK, TextLegibility.plan(sample(0.85), true).tone)
    }

    @Test
    fun `dark backgrounds take light text`() {
        assertEquals(TextTone.LIGHT, TextLegibility.plan(sample(0.10), true).tone)
    }

    @Test
    fun `midtone backgrounds always get a scrim`() {
        for (mean in listOf(0.40, 0.45, 0.50, 0.55, 0.60)) {
            val plan = TextLegibility.plan(sample(mean), blurSupported = true)
            assertTrue(
                "mean $mean should have been scrimmed, got ${plan.scrimAlpha}",
                plan.scrimAlpha > 0f,
            )
        }
    }

    // ---- the property that actually matters --------------------------------

    @Test
    fun `every background luminance ends up readable`() {
        var mean = 0.0
        val failures = mutableListOf<String>()
        while (mean <= 1.0) {
            for (blurSupported in listOf(true, false)) {
                for (variance in listOf(0.0, 0.05)) {
                    val plan = TextLegibility.plan(sample(mean, variance), blurSupported)
                    if (!plan.passesWcag) {
                        failures += "mean=%.2f var=%.2f blur=%s -> %.2f:1"
                            .format(mean, variance, blurSupported, plan.contrastRatio)
                    }
                }
            }
            mean += 0.01
        }
        assertTrue("contrast failures: $failures", failures.isEmpty())
    }

    @Test
    fun `scrim is never stronger than it needs to be`() {
        // Pure white background: dark text already passes, so no scrim at all.
        val plan = TextLegibility.plan(sample(1.0), blurSupported = true)
        assertEquals(0f, plan.scrimAlpha, 1e-6f)
        assertTrue(plan.passesWcag)
    }

    @Test
    fun `scrim alpha only ever lands on 0_05 steps`() {
        var mean = 0.0
        while (mean <= 1.0) {
            val alpha = TextLegibility.plan(sample(mean), true).scrimAlpha
            val steps = alpha / 0.05f
            assertTrue(
                "alpha $alpha at mean $mean is not a 0.05 step",
                kotlin.math.abs(steps - Math.round(steps)) < 1e-3,
            )
            mean += 0.01
        }
    }

    // ---- busy backgrounds --------------------------------------------------

    @Test
    fun `busy background gets a blur when the platform supports it`() {
        val plan = TextLegibility.plan(sample(0.5, variance = 0.09), blurSupported = true)
        assertEquals(LegibilityPlan.BLUR_RADIUS_DP, plan.blurRadiusDp, 1e-6f)
    }

    @Test
    fun `busy background falls back to a heavier scrim without blur`() {
        val busySample = sample(0.5, variance = 0.09)
        val withBlur = TextLegibility.plan(busySample, blurSupported = true)
        val withoutBlur = TextLegibility.plan(busySample, blurSupported = false)

        assertEquals(0f, withoutBlur.blurRadiusDp, 1e-6f)
        assertTrue(
            "expected a heavier scrim without blur: ${withoutBlur.scrimAlpha} vs ${withBlur.scrimAlpha}",
            withoutBlur.scrimAlpha > withBlur.scrimAlpha,
        )
    }

    @Test
    fun `flat background is not treated as busy`() {
        val plan = TextLegibility.plan(sample(0.9, variance = 0.0001), blurSupported = true)
        assertEquals(0f, plan.blurRadiusDp, 1e-6f)
    }

    // ---- compositing -------------------------------------------------------

    @Test
    fun `full alpha scrim replaces the background entirely`() {
        assertEquals(
            0.0,
            TextLegibility.compositeLuminance(1.0, scrimLuminance = 0.0, alpha = 1f),
            1e-6,
        )
    }

    @Test
    fun `zero alpha scrim leaves the background untouched`() {
        assertEquals(
            0.42,
            TextLegibility.compositeLuminance(0.42, scrimLuminance = 0.0, alpha = 0f),
            1e-6,
        )
    }

    @Test
    fun `a dark scrim monotonically darkens`() {
        var previous = Double.MAX_VALUE
        for (step in 0..10) {
            val alpha = step / 10f
            val luminance = TextLegibility.compositeLuminance(0.8, 0.0, alpha)
            assertTrue("not monotonic at alpha $alpha", luminance <= previous)
            previous = luminance
        }
    }
}

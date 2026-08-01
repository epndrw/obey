package com.obey.app.theme

import com.obey.app.data.theme.BackgroundCatalog
import com.obey.app.theme.legibility.LuminanceSample
import com.obey.app.theme.legibility.TextLegibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO

/**
 * Runs the real legibility maths over the real bundled images.
 *
 * This is the machine-checkable half of the visual verification gate: rather
 * than eyeballing screenshots, every shipped background is decoded, sampled over
 * the actual verse band, and asserted to reach WCAG AA. A regression in either
 * the images or the engine fails the build.
 */
class BundledBackgroundsTest {

    private val backgroundsDir: File by lazy {
        listOf(
            "src/main/assets/backgrounds",
            "app/src/main/assets/backgrounds",
        ).map(::File).firstOrNull { it.isDirectory }
            ?: error("backgrounds not found from ${File(".").absolutePath}")
    }

    /**
     * nature_illustrated is deliberately absent: every public-domain botanical
     * plate and woodblock print is on white paper and measured 0.54-1.00, far
     * above the dark-background bar, so the family ships empty.
     */
    private val families = listOf("nature_photo")

    private fun imagesIn(family: String): List<File> =
        File(backgroundsDir, family).listFiles { f: File -> f.name.endsWith("_1080.jpg") }
            ?.sortedBy { it.name }
            .orEmpty()

    /** Same 64px-wide downscale + band sampling the Android analyzer performs. */
    private fun sample(file: File, rect: NormalisedRect): LuminanceSample {
        val source: BufferedImage = ImageIO.read(file) ?: error("cannot decode ${file.name}")

        val targetWidth = 64
        val scale = targetWidth.toDouble() / source.width
        val targetHeight = maxOf(1, (source.height * scale).toInt())
        val scaled = BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB)
        scaled.createGraphics().apply {
            drawImage(source.getScaledInstance(targetWidth, targetHeight, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
            dispose()
        }

        val left = (rect.left * targetWidth).toInt().coerceIn(0, targetWidth - 1)
        val right = (rect.right * targetWidth).toInt().coerceIn(left + 1, targetWidth)
        val top = (rect.top * targetHeight).toInt().coerceIn(0, targetHeight - 1)
        val bottom = (rect.bottom * targetHeight).toInt().coerceIn(top + 1, targetHeight)

        val luminances = buildList {
            for (y in top until bottom) {
                for (x in left until right) {
                    val rgb = scaled.getRGB(x, y)
                    add(
                        TextLegibility.relativeLuminance(
                            (rgb shr 16) and 0xFF,
                            (rgb shr 8) and 0xFF,
                            rgb and 0xFF,
                        ),
                    )
                }
            }
        }
        val mean = luminances.average()
        val variance = luminances.sumOf { (it - mean) * (it - mean) } / luminances.size
        return LuminanceSample(mean, variance)
    }

    @Test
    fun `every bundled image is cropped to the phone aspect`() {
        for (family in families) {
            val images = imagesIn(family)
            assertTrue("$family has only ${images.size} images, expected 5+", images.size >= 5)

            for (image in images) {
                val decoded = ImageIO.read(image) ?: error("cannot decode ${image.name}")
                assertEquals("${image.name} width", 1080, decoded.width)
                assertEquals("${image.name} height", 2400, decoded.height)
            }
        }
    }

    @Test
    fun `every bundled image reaches WCAG AA under the verse band`() {
        val failures = mutableListOf<String>()

        for (family in families) {
            for (image in imagesIn(family)) {
                for (blurSupported in listOf(true, false)) {
                    val plan = TextLegibility.plan(
                        sample(image, NormalisedRect.VERSE_BAND),
                        blurSupported,
                    )
                    if (!plan.passesWcag) {
                        failures += "%s (blur=%s) -> %.2f:1"
                            .format(image.name, blurSupported, plan.contrastRatio)
                    }
                }
            }
        }
        assertTrue("images failing WCAG AA: $failures", failures.isEmpty())
    }

    /**
     * The gate asks specifically about the brightest and darkest image in each
     * family, since those are the extremes most likely to break.
     */
    @Test
    fun `brightest and darkest image in each family stay readable`() {
        for (family in families) {
            val measured = imagesIn(family).map { it to sample(it, NormalisedRect.VERSE_BAND) }
            if (measured.isEmpty()) continue

            val darkest = measured.minBy { it.second.mean }
            val brightest = measured.maxBy { it.second.mean }

            for ((label, entry) in listOf("darkest" to darkest, "brightest" to brightest)) {
                val plan = TextLegibility.plan(entry.second, blurSupported = true)
                println(
                    "%s %s: %s mean=%.3f tone=%s scrim=%.2f ratio=%.2f:1".format(
                        family, label, entry.first.name, entry.second.mean,
                        plan.tone, plan.scrimAlpha, plan.contrastRatio,
                    ),
                )
                assertTrue(
                    "$family $label (${entry.first.name}) only reached ${plan.contrastRatio}",
                    plan.passesWcag,
                )
            }
        }
    }

    /**
     * The manifest is what the app reads; the files are what it can draw.
     *
     * These drifted apart once: the fetcher wrote 14 nature_photo slugs, the
     * dark-image filter then deleted 9 of the files, and the launcher happily
     * selected one of the 9. Nothing was painted, the analyzer could not sample
     * it, and the home screen rendered dark text on a black window. Neither
     * side alone was wrong, so no existing test caught it.
     */
    @Test
    fun `manifest lists exactly the images that ship`() {
        val manifest = File(backgroundsDir, "manifest.json").readText()
        val listed = Regex("\"slug\"\\s*:\\s*\"([^\"]+)\"")
            .findAll(manifest).map { it.groupValues[1] }.toSet()
        val onDisk = backgroundsDir.listFiles { f: File -> f.isDirectory }
            .orEmpty()
            .flatMap { dir ->
                dir.listFiles { f: File -> f.name.endsWith("_1080.jpg") }
                    .orEmpty()
                    .map { it.name.removeSuffix("_1080.jpg") }
            }.toSet()

        assertEquals(
            "manifest entries with no image file",
            emptySet<String>(),
            listed - onDisk,
        )
        assertEquals(
            "image files missing from the manifest",
            emptySet<String>(),
            onDisk - listed,
        )
    }

    @Test
    fun `LICENSES covers every bundled file`() {
        val licences = File(backgroundsDir, "LICENSES.md")
        assertTrue("assets/backgrounds/LICENSES.md is missing", licences.exists())
        val text = licences.readText()

        val undocumented = families.flatMap { family ->
            imagesIn(family).map { it.name.removeSuffix("_1080.jpg") }
        }.filterNot { slug -> text.contains(slug) }

        assertTrue("not listed in LICENSES.md: $undocumented", undocumented.isEmpty())
    }

    @Test
    fun `every bundled image is genuinely dark`() {
        // Bright backgrounds force near-black text over a busy midtone and glare
        // at night; the whole UI now takes one tone from the background, so a
        // bright image would make the app list unreadable.
        for (family in families) {
            for (image in imagesIn(family)) {
                val sample = sample(image, NormalisedRect(0f, 0f, 1f, 1f))
                assertTrue(
                    "${image.name} is too bright (mean ${"%.3f".format(sample.mean)})",
                    sample.mean <= 0.30,
                )
            }
        }
    }

    @Test
    fun `LICENSES records only public domain licences`() {
        val text = File(backgroundsDir, "LICENSES.md").readText()
        // The fetcher rejects these, so their presence would mean a manual edit
        // slipped a non-public-domain file into the bundle.
        for (forbidden in listOf("CC BY-SA", "CC BY 2.0", "CC BY 3.0", "CC BY 4.0", "GFDL")) {
            val inTable = text.lines().filter { it.startsWith("| `") }.any { forbidden in it }
            assertTrue("a bundled image is licensed $forbidden", !inTable)
        }
    }

    // ---- daily rotation determinism ---------------------------------------

    @Test
    fun `the daily background is stable for a given date`() {
        val slugs = (1..10).map { "image_$it" }
        val date = LocalDate.of(2026, 7, 30)

        // Same date, repeated "restarts" -- must never differ.
        val picks = (1..50).map { BackgroundCatalog.slugForDate(slugs, date) }
        assertEquals(1, picks.toSet().size)
    }

    @Test
    fun `the daily background advances each day and wraps`() {
        val slugs = (1..10).map { "image_$it" }
        val start = LocalDate.of(2026, 1, 1)

        val overTenDays = (0 until 10).map {
            BackgroundCatalog.slugForDate(slugs, start.plusDays(it.toLong()))
        }
        assertEquals("ten days should cover ten distinct images", 10, overTenDays.toSet().size)

        // And wraps cleanly rather than going out of bounds.
        assertEquals(
            BackgroundCatalog.slugForDate(slugs, start),
            BackgroundCatalog.slugForDate(slugs, start.plusDays(10)),
        )
    }
}

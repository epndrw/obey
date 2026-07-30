package com.obey.app.theme.legibility

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.obey.app.data.theme.LegibilityCacheEntity
import com.obey.app.data.theme.ThemeDao
import com.obey.app.theme.BackgroundSource
import com.obey.app.theme.NormalisedRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Samples a background and produces a [LegibilityPlan] for the verse band.
 *
 * The expensive path runs once per (image, rect) and is cached in Room; after
 * that it is a single indexed lookup. Analysis must never run during
 * composition.
 */
class BackgroundAnalyzer(
    private val context: Context,
    private val dao: ThemeDao,
) {

    private val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    suspend fun planFor(
        source: BackgroundSource,
        rect: NormalisedRect = NormalisedRect.VERSE_BAND,
    ): LegibilityPlan = withContext(Dispatchers.IO) {
        when (source) {
            // Flat theme background: the theme already guarantees its own contrast.
            is BackgroundSource.Pure -> LegibilityPlan(
                tone = TextTone.DARK,
                scrimAlpha = 0f,
                blurRadiusDp = 0f,
                contrastRatio = TextLegibility.contrastRatio(
                    TextLegibility.relativeLuminance(0x0A, 0x0A, 0x0A),
                    TextLegibility.relativeLuminance(0xFF, 0xFF, 0xFF),
                ),
            )

            // Gradients are known analytically, so there is nothing to decode:
            // sample the two stops directly and skip the bitmap path entirely.
            is BackgroundSource.Gradient -> cached(source.key, rect) {
                TextLegibility.plan(gradientSample(source, rect), blurSupported)
            }

            is BackgroundSource.Asset -> cached(source.key, rect) {
                val sample = sampleAsset(source.path, rect)
                    ?: LuminanceSample(mean = 0.5, variance = 0.09) // treat unknown as worst case
                TextLegibility.plan(sample, blurSupported)
            }
        }
    }

    private suspend fun cached(
        sourceKey: String,
        rect: NormalisedRect,
        compute: () -> LegibilityPlan,
    ): LegibilityPlan {
        val key = "$sourceKey#${rect.cacheKey()}"
        dao.legibility(key)?.let { return it.toPlan() }

        val plan = compute()
        dao.upsertLegibility(LegibilityCacheEntity.from(key, plan))
        return plan
    }

    /**
     * Mean/variance of a gradient inside [rect].
     *
     * A vertical two-stop gradient is linear in sRGB, so the band's colours are
     * just the interpolation between the stops at the band's top and bottom.
     */
    private fun gradientSample(
        gradient: BackgroundSource.Gradient,
        rect: NormalisedRect,
    ): LuminanceSample {
        val samples = (0..SAMPLE_STEPS).map { step ->
            val t = rect.top + (rect.bottom - rect.top) * (step.toFloat() / SAMPLE_STEPS)
            val colour = lerp(gradient.top, gradient.bottom, t)
            TextLegibility.relativeLuminance(
                (colour.red * 255).roundToInt(),
                (colour.green * 255).roundToInt(),
                (colour.blue * 255).roundToInt(),
            )
        }
        return statisticsOf(samples)
    }

    private fun lerp(from: Color, to: Color, t: Float): Color {
        val clamped = t.coerceIn(0f, 1f)
        return Color(
            red = from.red + (to.red - from.red) * clamped,
            green = from.green + (to.green - from.green) * clamped,
            blue = from.blue + (to.blue - from.blue) * clamped,
        )
    }

    /** Decode to ~64px wide, then read only the pixels under the verse band. */
    private fun sampleAsset(assetPath: String, rect: NormalisedRect): LuminanceSample? {
        val bitmap = decodeDownscaled(assetPath) ?: return null
        return try {
            val left = (rect.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
            val right = (rect.right * bitmap.width).roundToInt().coerceIn(left + 1, bitmap.width)
            val top = (rect.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
            val bottom = (rect.bottom * bitmap.height).roundToInt()
                .coerceIn(top + 1, bitmap.height)

            val width = right - left
            val height = bottom - top
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, left, top, width, height)

            statisticsOf(
                pixels.map { pixel ->
                    TextLegibility.relativeLuminance(
                        (pixel shr 16) and 0xFF,
                        (pixel shr 8) and 0xFF,
                        pixel and 0xFF,
                    )
                },
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeDownscaled(assetPath: String): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, bounds) }

        val options = BitmapFactory.Options().apply {
            inSampleSize = max(1, bounds.outWidth / TARGET_SAMPLE_WIDTH)
        }
        context.assets.open(assetPath).use { BitmapFactory.decodeStream(it, null, options) }
    }.onFailure { Log.e(TAG, "could not sample $assetPath", it) }.getOrNull()

    private fun statisticsOf(values: List<Double>): LuminanceSample {
        if (values.isEmpty()) return LuminanceSample(0.5, 0.09)
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return LuminanceSample(mean, variance)
    }

    private companion object {
        const val TARGET_SAMPLE_WIDTH = 64
        const val SAMPLE_STEPS = 32
        const val TAG = "BackgroundAnalyzer"
    }
}

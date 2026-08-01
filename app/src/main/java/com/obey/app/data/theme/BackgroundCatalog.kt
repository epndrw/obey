package com.obey.app.data.theme

import android.content.Context
import android.util.Log
import com.obey.app.theme.BackgroundMode
import com.obey.app.theme.BackgroundSource
import com.obey.app.theme.MinimalGraphics
import com.obey.app.theme.ThemeFamily
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate

/**
 * Knows which backgrounds exist and which one belongs to a given day.
 *
 * The asset list comes from backgrounds/manifest.json, written by
 * tools/fetch_backgrounds.py, so adding images never means editing Kotlin.
 */
class BackgroundCatalog(private val context: Context) {

    private val slugsByFamily: Map<ThemeFamily, List<String>> by lazy { loadManifest() }

    fun slugs(family: ThemeFamily): List<String> = when (family) {
        ThemeFamily.PURE -> emptyList()
        ThemeFamily.MINIMAL_GRAPHIC -> MinimalGraphics.ALL.map { it.id }
        else -> slugsByFamily[family].orEmpty()
    }

    /**
     * Slugs whose image file is genuinely present in the APK.
     *
     * The manifest is written by tools/fetch_backgrounds.py and the images are
     * pruned afterwards by the dark-image filter, so the two can drift apart.
     * When they did, the launcher picked a slug with no file: nothing was
     * painted, the analyzer could not sample it, and the home screen ended up
     * dark text on a black window. Trusting the filesystem over the manifest
     * makes that unreachable no matter what the JSON says.
     */
    private fun shippedSlugs(family: ThemeFamily): List<String> {
        val folder = family.assetFolder ?: return slugs(family)
        val files = runCatching { context.assets.list("backgrounds/$folder") }
            .getOrNull().orEmpty().toSet()
        return slugs(family).filter { "${it}_$SHIPPED_WIDTH.jpg" in files }
    }

    /**
     * The background for [date].
     *
     * DAILY is derived from the epoch day, so it is stable across process
     * restarts and app reinstalls on the same day -- no stored state, no
     * randomness that could drift.
     */
    fun backgroundFor(
        family: ThemeFamily,
        mode: BackgroundMode,
        fixedSlug: String?,
        screenWidth: Int,
        date: LocalDate = LocalDate.now(),
    ): BackgroundSource {
        if (family == ThemeFamily.PURE) return BackgroundSource.Pure

        val available =
            if (family == ThemeFamily.MINIMAL_GRAPHIC) slugs(family) else shippedSlugs(family)
        if (available.isEmpty()) return BackgroundSource.Pure

        val slug = when (mode) {
            BackgroundMode.FIXED -> fixedSlug?.takeIf { it in available } ?: available.first()
            BackgroundMode.DAILY -> slugForDate(available, date)
        }

        if (family == ThemeFamily.MINIMAL_GRAPHIC) {
            return MinimalGraphics.ALL.firstOrNull { it.id == slug } ?: BackgroundSource.Pure
        }

        return BackgroundSource.Asset(
            family = family,
            slug = slug,
            // One shipped width, already cropped to the display aspect.
            width = SHIPPED_WIDTH,
        )
    }

    private fun loadManifest(): Map<ThemeFamily, List<String>> = runCatching {
        val raw = context.assets.open(MANIFEST).bufferedReader().use { it.readText() }
        val root = Json.parseToJsonElement(raw).jsonObject

        buildMap {
            for (family in ThemeFamily.entries) {
                val folder = family.assetFolder ?: continue
                val entries = root[folder] as? JsonArray ?: continue
                put(
                    family,
                    entries.mapNotNull { element ->
                        (element as? JsonObject)?.get("slug")?.jsonPrimitive?.content
                    },
                )
            }
        }
    }.onFailure { Log.w(TAG, "no background manifest; image families disabled", it) }
        .getOrElse { emptyMap() }

    companion object {
        private const val MANIFEST = "backgrounds/manifest.json"
        private const val SHIPPED_WIDTH = 1080
        private const val TAG = "BackgroundCatalog"

        /**
         * Which image belongs to [date].
         *
         * Pure and derived only from the epoch day, so the same date always maps
         * to the same image with no stored state to drift or be lost on restart.
         */
        fun slugForDate(available: List<String>, date: LocalDate): String =
            available[date.toEpochDay().mod(available.size)]
    }
}

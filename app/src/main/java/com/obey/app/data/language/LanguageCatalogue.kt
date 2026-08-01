package com.obey.app.data.language

import android.content.Context
import com.obey.app.data.verse.BibleTextSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * One language the app can be used in.
 *
 * A pack is a Bible, not an interface translation: the UI strings for every
 * language are bundled in the APK (225 strings is a few kilobytes), and only the
 * ~8.5 MB Bible is worth downloading.
 */
data class LanguagePack(
    /** BCP-47 tag driving both the UI locale and date formatting, e.g. "cs". */
    val languageTag: String,
    /** Translation code, matching the `translations` row inside the pack file. */
    val translationCode: String,
    /** The language's name in its own script — never translated. */
    val endonym: String,
    val translationName: String,
    val licence: String,
    /** Null until the pack has been built and published. */
    val url: String?,
    val sha256: String?,
    val sizeBytes: Long,
) {
    /** English ships inside the APK and can never be removed. */
    val isBundled: Boolean get() = translationCode == BibleTextSource.DEFAULT_TRANSLATION

    /**
     * Whether this pack can actually be obtained.
     *
     * An entry with no URL is listed but not offered: better to show a language
     * as "not yet available" than to start a download that cannot succeed.
     */
    val isDownloadable: Boolean get() = !isBundled && url != null && sha256 != null
}

/**
 * The shipped list of language packs.
 *
 * Read from assets rather than hardcoded in Kotlin, so publishing a pack is a
 * data change (rerun the builder, ship the new JSON) and never a code change.
 * Same reasoning as BackgroundCatalog and its manifest.
 */
class LanguageCatalogue(private val context: Context) {

    val packs: List<LanguagePack> by lazy { load() }

    fun byLanguageTag(tag: String): LanguagePack? = packs.firstOrNull { it.languageTag == tag }

    fun byTranslation(code: String): LanguagePack? =
        packs.firstOrNull { it.translationCode == code }

    /** The pack every fallback path lands on. */
    val english: LanguagePack
        get() = byTranslation(BibleTextSource.DEFAULT_TRANSLATION)
            ?: error("language_packs.json must contain the bundled English pack")

    private fun load(): List<LanguagePack> = runCatching {
        val raw = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        parse(raw)
    }.getOrElse {
        // A corrupt catalogue must not brick the launcher; English alone still works.
        listOf(FALLBACK_ENGLISH)
    }

    companion object {
        private const val ASSET_PATH = "language_packs.json"

        private val FALLBACK_ENGLISH = LanguagePack(
            languageTag = "en",
            translationCode = BibleTextSource.DEFAULT_TRANSLATION,
            endonym = "English",
            translationName = "World English Bible",
            licence = "Public domain",
            url = null,
            sha256 = null,
            sizeBytes = 0,
        )

        /** Pure, so the catalogue's shape is unit testable without Android. */
        fun parse(raw: String): List<LanguagePack> =
            Json.parseToJsonElement(raw).jsonObject.getValue("packs").jsonArray.map { element ->
                val obj = element.jsonObject
                // contentOrNull maps JSON null to Kotlin null, which is exactly
                // how an unpublished pack is expressed.
                fun text(key: String): String? = obj[key]?.jsonPrimitive?.contentOrNull

                LanguagePack(
                    languageTag = text("languageTag").orEmpty(),
                    translationCode = text("translationCode").orEmpty(),
                    endonym = text("endonym").orEmpty(),
                    translationName = text("translationName").orEmpty(),
                    licence = text("licence").orEmpty(),
                    url = text("url"),
                    sha256 = text("sha256"),
                    sizeBytes = text("sizeBytes")?.toLongOrNull() ?: 0L,
                )
            }
    }
}

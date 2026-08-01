package com.obey.app.language

import com.obey.app.data.language.LanguageCatalogue
import com.obey.app.data.verse.BibleTextSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the shipped language catalogue.
 *
 * The licensing rule for this project is public domain only, and a pack is a
 * whole Bible redistributed by us. That makes the catalogue the single most
 * important file to keep honest, so it is checked by the build rather than by
 * remembering.
 */
class LanguagePackTest {

    private val catalogueFile: File by lazy {
        listOf(
            "src/main/assets/language_packs.json",
            "app/src/main/assets/language_packs.json",
        ).map(::File).firstOrNull { it.isFile }
            ?: error("language_packs.json not found from ${File(".").absolutePath}")
    }

    private val packs by lazy { LanguageCatalogue.parse(catalogueFile.readText()) }

    @Test
    fun `every pack is public domain`() {
        val offenders = packs.filterNot { it.licence.lowercase().contains("public domain") }
        assertTrue(
            "these packs are not public domain: ${offenders.map { it.translationCode to it.licence }}",
            offenders.isEmpty(),
        )
    }

    @Test
    fun `the twelve promised languages are all present`() {
        val expected = listOf(
            "en", "cs", "uk", "pl", "ru", "de", "fr", "es", "pt", "it", "zh", "ar",
        )
        assertEquals(expected.sorted(), packs.map { it.languageTag }.sorted())
    }

    @Test
    fun `language tags and translation codes are both unique`() {
        // Two packs sharing a code would fight over one bible_<CODE>.db file.
        assertEquals(packs.size, packs.map { it.languageTag }.distinct().size)
        assertEquals(packs.size, packs.map { it.translationCode }.distinct().size)
    }

    @Test
    fun `english is bundled and is the fallback everything lands on`() {
        val english = packs.single { it.translationCode == BibleTextSource.DEFAULT_TRANSLATION }
        assertTrue("English must be the bundled pack", english.isBundled)
        assertFalse("the bundled pack must never be downloadable", english.isDownloadable)
    }

    @Test
    fun `no pack is offered for download without a checksum`() {
        // Downloading 8 MB we cannot verify is how a corrupt or tampered Bible
        // would get installed silently.
        val unverifiable = packs.filter { it.url != null && it.sha256 == null }
        assertTrue("packs with a URL but no sha256: $unverifiable", unverifiable.isEmpty())
    }

    @Test
    fun `every pack names itself in its own script`() {
        val blank = packs.filter { it.endonym.isBlank() || it.translationName.isBlank() }
        assertTrue("packs missing endonym or translation name: $blank", blank.isEmpty())

        // The picker is scanned by people looking for a word they recognise, so
        // the non-Latin languages must not have been left as English labels.
        assertEquals("Українська", packs.single { it.languageTag == "uk" }.endonym)
        assertEquals("中文", packs.single { it.languageTag == "zh" }.endonym)
        assertNotNull(packs.single { it.languageTag == "ar" }.endonym)
    }

    @Test
    fun `unpublished packs are listed but not downloadable`() {
        // Phase A ships the full list with no URLs yet; the UI must show them
        // as unavailable rather than starting a download that cannot succeed.
        packs.filter { it.url == null && !it.isBundled }.forEach {
            assertFalse("${it.translationCode} has no URL yet", it.isDownloadable)
        }
    }
}

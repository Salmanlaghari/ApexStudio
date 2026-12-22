package com.apexstudio.app.data.template

import com.apexstudio.app.data.audio.FreeRoyaltyMusic
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.io.File
import java.nio.charset.StandardCharsets

@RunWith(JUnit4::class)
class TemplateCatalogRepositoryTest {

    private fun loadFixtureText(): String {
        val stream = javaClass.classLoader?.getResourceAsStream("template_catalog_fixture.json")
        if (stream != null) {
            return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        }
        val candidates = listOf(
            File("src/test/resources/template_catalog_fixture.json"),
            File("app/src/test/resources/template_catalog_fixture.json")
        )
        return candidates.first { it.exists() }.readText(StandardCharsets.UTF_8)
    }

    private fun parseFixture(): TemplateCatalogManifest {
        return Json { ignoreUnknownKeys = true; coerceInputValues = true }
            .decodeFromString<TemplateCatalogManifest>(loadFixtureText())
    }

    @Test
    fun manifest_parses_into_two_packages() {
        val manifest = parseFixture()
        assertEquals(2, manifest.count)
        assertEquals(2, manifest.packages.size)
        assertEquals("tpl_trending_0001", manifest.packages[0].id)
        assertEquals("Trending", manifest.packages[0].category)
        assertEquals("tpl_wedding_0001", manifest.packages[1].id)
        assertEquals("Wedding", manifest.packages[1].category)
        assertEquals(4, manifest.packages[0].slotCount)
        assertEquals(12000, manifest.packages[0].durationMs)
    }

    @Test
    fun package_total_duration_matches_slots() {
        val manifest = parseFixture()
        manifest.packages.forEach { pkg ->
            assertEquals(pkg.durationMs, pkg.totalDurationMs)
            assertEquals(pkg.slotCount, pkg.recipe.slots.size)
        }
    }

    @Test
    fun all_packages_have_checksums() {
        val manifest = parseFixture()
        manifest.packages.forEach { pkg ->
            assertTrue(pkg.packageSha256.isNotBlank())
            assertTrue(pkg.previewImageSha256.isNotBlank())
            assertTrue(pkg.packagePath.isNotBlank())
            assertTrue(pkg.previewPath.isNotBlank())
            assertTrue(pkg.musicTrack.id.isNotBlank())
        }
    }

    @Test
    fun bundledCatalogEntry_recipeIsValidAndAppliesOffline() {
        // Mirrors what loadBundledCatalog produces via defaultRecipe for one
        // bundled catalog entry — no Drive catalog URL, no network required.
        val entry = TemplateCatalogIndexEntry(
            id = "tpl_test_001",
            name = "Test Template",
            category = "Trending",
            durationMs = 12000,
            slotCount = 4,
            aspectRatio = "9:16",
            packagePath = "packages/tpl_test_001.json",
            packageSha256 = "0".repeat(64),
            previewPath = "previews/tpl_test_001.png",
            previewImageSha256 = "1".repeat(64),
            musicTrack = TemplateMusicReference(
                id = "mu_edm_phonk",
                title = "Night Drive",
                source = "royalty",
                bpm = 145,
                durationMs = 60000
            ),
            sizeBytes = 1234
        )
        val recipe = TemplateCatalogRepository.defaultRecipeForTest(entry)
        val pkg = TemplatePackage(
            id = entry.id,
            name = entry.name,
            category = entry.category,
            durationMs = entry.durationMs,
            slotCount = entry.slotCount,
            aspectRatio = entry.aspectRatio,
            packagePath = entry.packagePath,
            packageSha256 = entry.packageSha256,
            previewPath = entry.previewPath,
            previewImageSha256 = entry.previewImageSha256,
            musicTrack = entry.musicTrack,
            recipe = recipe,
            sizeBytes = entry.sizeBytes
        )
        val template = TemplateCatalogRepository.asApexTemplate(pkg)

        // Recipe passes strict validation -> safe to preview/export offline.
        val reasons = ApexTemplateCatalog.reasonsFor(template)
        assertTrue("Template not usable: $reasons", reasons.isEmpty())

        // Distinct, real timeline data.
        assertTrue(template.clipSlots.isNotEmpty())
        assertEquals(4, template.clipSlots.size)
        assertEquals(12000, template.totalDurationMs)
        template.clipSlots.forEach { slot ->
            assertTrue(slot.durationMs % 100L == 0L)
            assertTrue(slot.transition.isNotBlank())
            assertTrue(slot.filter.isNotBlank())
            assertTrue(slot.effect.isNotBlank())
        }

        // Music resolves offline from the bundled royalty catalog (no network).
        assertTrue(
            "Music track not in offline catalog: ${template.musicTrack.id}",
            FreeRoyaltyMusic.CATALOG.any { it.id == template.musicTrack.id }
        )
        assertTrue(template.musicTrack.durationMs >= template.totalDurationMs)

        // text style + background are fully specified (in-frame text, no black bars).
        assertTrue(template.textStyle.sampleTitle.isNotBlank())
        assertTrue(template.textStyle.sampleSubtitle.isNotBlank())
        assertTrue(ApexTemplateCatalog.isOpaque(template.themeBackground.fallbackStartArgb))
        assertTrue(ApexTemplateCatalog.isOpaque(template.themeBackground.fallbackEndArgb))
    }

    @Test
    fun bundledCatalogEveryEntryValidatesCleanly() {
        val stream = javaClass.classLoader?.getResourceAsStream("templates/catalog_index.json")
            ?: error("templates/catalog_index.json not found on test classpath")
        val index: TemplateCatalogIndex = Json { ignoreUnknownKeys = true; coerceInputValues = true }
            .decodeFromString(stream.bufferedReader().use { it.readText() })

        assertTrue("bundled catalog must contain entries", index.packages.isNotEmpty())

        val problems = mutableListOf<String>()
        index.packages.forEach { entry ->
            val recipe = TemplateCatalogRepository.defaultRecipeForTest(entry)
            val pkg = TemplatePackage(
                id = entry.id, name = entry.name, category = entry.category,
                durationMs = entry.durationMs, slotCount = entry.slotCount,
                aspectRatio = entry.aspectRatio, packagePath = entry.packagePath,
                packageSha256 = entry.packageSha256, previewPath = entry.previewPath,
                previewImageSha256 = entry.previewImageSha256, musicTrack = entry.musicTrack,
                recipe = recipe, sizeBytes = entry.sizeBytes
            )
            val template = TemplateCatalogRepository.asApexTemplate(pkg)
            val reasons = ApexTemplateCatalog.reasonsFor(template)
            if (reasons.isNotEmpty()) {
                problems.add("${entry.id}: ${reasons.joinToString("; ")}")
            }
        }

        if (problems.isNotEmpty()) {
            problems.forEach { System.err.println("UNUSABLE bundled entry: $it") }
        }
        assertEquals(
            "All ${index.packages.size} bundled catalog entries must validate cleanly " +
                "(no unknown category / filter / effect / transition / music). Problems: ${problems.take(5)}",
            0, problems.size
        )
    }
}

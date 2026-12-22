package com.apexstudio.app.data.template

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
}

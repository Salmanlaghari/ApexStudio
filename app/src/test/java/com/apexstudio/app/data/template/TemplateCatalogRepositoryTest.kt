package com.apexstudio.app.data.template

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.io.File
import java.nio.charset.StandardCharsets
import kotlinx.serialization.json.Json

@RunWith(JUnit4::class)
class TemplateCatalogRepositoryTest {

    @Test
    fun manifest_parses_into_two_packages() {
        val json = File("app/src/test/resources/template_catalog_fixture.json")
            .readBytes()
        val manifest = Json { ignoreUnknownKeys = true; coerceInputValues = true }
            .decodeFromString<TemplateCatalogManifest>(String(json, StandardCharsets.UTF_8))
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
        val manifest = Json { ignoreUnknownKeys = true; coerceInputValues = true }
            .decodeFromString<TemplateCatalogManifest>(
                File("app/src/test/resources/template_catalog_fixture.json")
                    .readText(StandardCharsets.UTF_8)
            )
        manifest.packages.forEach { pkg ->
            assertEquals(pkg.durationMs, pkg.totalDurationMs)
            assertEquals(pkg.slotCount, pkg.recipe.slots.size)
        }
    }

    @Test
    fun all_packages_have_checksums() {
        val manifest = Json { ignoreUnknownKeys = true; coerceInputValues = true }
            .decodeFromString<TemplateCatalogManifest>(
                File("app/src/test/resources/template_catalog_fixture.json")
                    .readText(StandardCharsets.UTF_8)
            )
        manifest.packages.forEach { pkg ->
            assertTrue(pkg.packageSha256.isNotBlank())
            assertTrue(pkg.previewImageSha256.isNotBlank())
            assertTrue(pkg.packageUrl.isNotBlank())
            assertTrue(pkg.previewImageUrl.isNotBlank())
            assertTrue(pkg.musicTrack.id.isNotBlank())
        }
    }
}

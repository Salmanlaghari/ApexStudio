package com.apexstudio.app.data.gl

import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.ui.screens.editor.resolveActiveTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionCatalogTest {

    @Test
    fun `catalog contains over 500 unique real transitions`() {
        val all = TransitionCatalog.all
        assertTrue("Expected at least 500 transitions, got ${all.size}", all.size >= 500)
        assertEquals(all.size, TransitionCatalog.totalCount)
        assertEquals("Duplicate transition IDs detected", all.size, all.map { it.id }.toSet().size)
    }

    @Test
    fun `all 16 shader modes are actively used across catalog`() {
        val usedModes = TransitionCatalog.all.map { it.shaderMode }.toSet()
        assertEquals(TransitionShaderMode.entries.toSet(), usedModes)
    }

    @Test
    fun `legacy ids and aliases resolve cleanly`() {
        val legacyIds = listOf(
            "cross_dissolve", "fade_black", "fade_white",
            "wipe_left", "wipe_right", "wipe_up", "wipe_down",
            "clock_wipe", "zoom_blur", "slide_left", "slide_right",
            "slide_up", "glitch", "light_leak"
        )
        for (id in legacyIds) {
            val spec = TransitionCatalog.byId(id)
            assertNotNull("Missing legacy transition id: $id", spec)
            assertEquals(id, spec!!.id)
        }
        val aliases = listOf("cross", "dissolve", "wipe", "zoom", "zoom_push", "slide", "dip_black", "dip_white", "flash", "radial_wipe")
        for (alias in aliases) {
            assertTrue(TransitionCatalog.resolveOrDefault(alias).id.isNotBlank())
        }
    }

    @Test
    fun `all transition params are finite and sanitized`() {
        for (spec in TransitionCatalog.all) {
            val p = spec.params.sanitized()
            assertTrue(p.dirX.isFinite() && p.dirY.isFinite())
            assertTrue(p.dirX * p.dirX + p.dirY * p.dirY > 0.5f)
            assertTrue(p.softness > 0f && p.softness.isFinite())
            assertTrue(p.gridCells >= 2f && p.gridCells.isFinite())
            assertTrue(p.intensity in 0f..1.5f)
            assertTrue(spec.defaultDurationMs in 100L..3000L)
        }
    }

    @Test
    fun `all easing curves stay finite inside unit interval`() {
        val samples = listOf(-0.2f, 0f, 0.25f, 0.5f, 0.75f, 1f, 1.5f, Float.NaN)
        for (easing in TransitionEasing.entries) {
            for (t in samples) {
                val out = easing.apply(t)
                assertTrue(out.isFinite() && out in 0f..1f)
            }
        }
    }

    @Test
    fun `resolveActiveTransition triggers strictly inside trimmed junction window`() {
        val clipA = MediaClip(
            id = "clip_a",
            name = "a.mp4",
            uri = "file:///tmp/a.mp4",
            durationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 6_000L,
            type = ClipType.VIDEO
        )
        val clipB = MediaClip(
            id = "clip_b",
            name = "b.mp4",
            uri = "file:///tmp/b.mp4",
            durationMs = 5_000L,
            trimStartMs = 0L,
            trimEndMs = 5_000L,
            type = ClipType.VIDEO
        )
        val transition = ClipTransition(
            fromClipId = "clip_a",
            toClipId = "clip_b",
            type = "cross_dissolve",
            durationMs = 800L
        )
        assertNull(resolveActiveTransition(listOf(clipA, clipB), listOf(transition), 1_000L))
        assertNull(resolveActiveTransition(listOf(clipA, clipB), listOf(transition), 3_599L))
        assertNull(resolveActiveTransition(listOf(clipA, clipB), listOf(transition), 4_401L))
        val mid = resolveActiveTransition(listOf(clipA, clipB), listOf(transition), 4_000L)
        assertNotNull(mid)
        assertEquals("cross_dissolve", mid!!.spec.id)
        assertEquals(0.5f, mid.progress, 0.01f)
    }

    @Test
    fun `search finds matching transitions and empty query returns full catalog`() {
        assertEquals(TransitionCatalog.totalCount, TransitionCatalog.search("").size)
        val glitches = TransitionCatalog.search("glitch")
        assertTrue(glitches.isNotEmpty())
        assertTrue(glitches.all {
            it.name.contains("glitch", ignoreCase = true) ||
                it.id.contains("glitch", ignoreCase = true) ||
                it.category.label.contains("glitch", ignoreCase = true) ||
                it.shaderMode.label.contains("glitch", ignoreCase = true) ||
                (it.tag?.contains("glitch", ignoreCase = true) == true) ||
                it.badgeText.contains("glitch", ignoreCase = true)
        })
    }
}

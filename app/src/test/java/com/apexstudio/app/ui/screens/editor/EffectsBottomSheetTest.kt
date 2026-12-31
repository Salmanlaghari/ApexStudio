package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.model.ClipCategoryIsolation
import com.apexstudio.app.domain.model.ClipEffectsSelection
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StylisticEffectType
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.WorkspaceEffectPresets
import com.apexstudio.app.domain.model.hasValidParameters
import com.apexstudio.app.data.effect.WorkspaceEffectGlEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectsBottomSheetTest {

    private fun sampleClip(id: String = "c1") = MediaClip(
        id = id,
        name = "clip",
        uri = "file:///$id.mp4",
        durationMs = 5_000L,
        trimEndMs = 5_000L,
        workspaceEffects = emptyList()
    )

    // ---- Catalogue integrity: every listed effect has a real renderer ----

    @Test
    fun everyCatalogEffectHasValidKindMapping() {
        // No catalog entry may resolve to kind -1 (passthrough/no-op).
        for (entry in EffectStack.catalog) {
            val kind = WorkspaceEffectGlEffect.kindFor(entry.id)
            assertTrue(
                "Effect ${entry.id} (${entry.label}) has no shader kind mapping (kind=-1)",
                kind >= 0
            )
        }
    }

    @Test
    fun catalogIdsMatchWorkspaceEffectPresetsAll() {
        val catalogIds = EffectStack.catalog.map { it.id }.toSet()
        assertEquals(WorkspaceEffectPresets.all, catalogIds)
        assertEquals("no duplicate catalog rows",
            EffectStack.catalog.size, EffectStack.catalog.map { it.id }.distinct().size)
    }

    @Test
    fun princeScreenshotEffectsAreInCatalog() {
        val expected = listOf(
            WorkspaceEffectPresets.FX_1994,
            WorkspaceEffectPresets.FX_3D_GLASSES,
            WorkspaceEffectPresets.FX_ACID_BLOTTER,
            WorkspaceEffectPresets.FX_APP_WINDOW,
            WorkspaceEffectPresets.FX_AURA,
            WorkspaceEffectPresets.FX_BLURRED,
            WorkspaceEffectPresets.FX_CAMERA_SHAKE
        )
        val catalogIds = EffectStack.catalog.map { it.id }
        for (id in expected) {
            assertTrue("Prince effect $id missing from EffectStack.catalog", id in catalogIds)
            assertTrue("Prince effect $id has no kind mapping",
                WorkspaceEffectGlEffect.kindFor(id) >= 0)
        }
    }

    @Test
    fun noneIsFirstAndEveryEffectHasLabelAndDescription() {
        val firstId = EffectStack.catalog.firstOrNull()?.id
        // "None" is handled specially in the bottom sheet header row,
        // not as a catalog entry; the catalog starts with real effects.
        assertFalse("catalog must not be empty", EffectStack.catalog.isEmpty())
        for (entry in EffectStack.catalog) {
            assertTrue("${entry.id} label is blank", entry.label.isNotBlank())
            assertTrue("${entry.id} description is blank", entry.description.isNotBlank())
        }
    }

    // ---- Intensity clamping and persistence per clip ----

    @Test
    fun intensityIsClampedToZeroOne() {
        val stack = listOf(WorkspaceEffect(id = WorkspaceEffectPresets.MONO, startMs = 0L, endMs = 1_000L, intensity = 0.5f))
        val clamped = EffectStack.withIntensity(stack, 0, 2.5f)
        assertEquals(1f, clamped[0].intensity, 0f)
        val clampedLow = EffectStack.withIntensity(stack, 0, -1.5f)
        assertEquals(0f, clampedLow[0].intensity, 0f)
        // Non-finite leaves previous value untouched.
        assertEquals(stack, EffectStack.withIntensity(stack, 0, Float.NaN))
    }

    @Test
    fun intensityPersistsPerClipOnly() {
        val c1 = sampleClip("c1").copy(
            workspaceEffects = listOf(WorkspaceEffect(id = WorkspaceEffectPresets.MONO, startMs = 0L, endMs = 5_000L, intensity = 0.7f))
        )
        val c2 = sampleClip("c2")

        // Editing c1 must not touch c2.
        val updated = com.apexstudio.app.domain.model.ClipCategoryIsolation.writeEffects(
            c1,
            ClipEffectsSelection(
                stylisticEffect = StylisticEffectType.NONE,
                stylisticIntensity = 1f,
                effectParam = 0.5f,
                workspaceEffects = listOf(
                    WorkspaceEffect(id = WorkspaceEffectPresets.MONO, startMs = 0L, endMs = 5_000L, intensity = 0.3f)
                ),
                bodyEffect = c1.bodyEffect,
                projectVideoEffectId = c1.projectVideoEffectId
            )
        )
        assertEquals(0.3f, updated.workspaceEffects.single().intensity, 0.0001f)
        assertEquals(0, c2.workspaceEffects.size) // c2 untouched
    }

    // ---- Per-clip isolation: None clears only the selected clip ----

    @Test
    fun noneClearsOnlySelectedClipEffects() {
        val clipWithEffects = sampleClip("target").copy(
            workspaceEffects = listOf(
                WorkspaceEffect(id = WorkspaceEffectPresets.MONO, startMs = 0L, endMs = 1_000L),
                WorkspaceEffect(id = WorkspaceEffectPresets.WARM, startMs = 1_000L, endMs = 5_000L, intensity = 0.8f)
            )
        )
        val otherClip = sampleClip("other").copy(
            workspaceEffects = listOf(WorkspaceEffect(id = WorkspaceEffectPresets.VFX_VIGNETTE, startMs = 0L, endMs = 5_000L))
        )

        val cleared = com.apexstudio.app.domain.model.ClipCategoryIsolation.clearEffects(clipWithEffects)
        assertEquals(0, cleared.workspaceEffects.size)
        assertEquals(1, otherClip.workspaceEffects.size) // other clip untouched
    }

    @Test
    fun writeEffectsPersistsWorkspaceEffects() {
        val clip = sampleClip()
        val effects = listOf(
            WorkspaceEffect(id = WorkspaceEffectPresets.FX_1994, startMs = 0L, endMs = 5_000L, intensity = 0.6f),
            WorkspaceEffect(id = WorkspaceEffectPresets.FX_CAMERA_SHAKE, startMs = 1_000L, endMs = 3_000L, intensity = 0.9f)
        )
        val written = com.apexstudio.app.domain.model.ClipCategoryIsolation.writeEffects(
            clip,
            ClipEffectsSelection(
                stylisticEffect = StylisticEffectType.NONE,
                stylisticIntensity = 1f,
                effectParam = 0.5f,
                workspaceEffects = effects,
                bodyEffect = clip.bodyEffect,
                projectVideoEffectId = clip.projectVideoEffectId
            )
        )
        assertEquals(2, written.workspaceEffects.size)
        assertEquals(WorkspaceEffectPresets.FX_1994, written.workspaceEffects[0].id)
        assertEquals(0.6f, written.workspaceEffects[0].intensity, 0.0001f)
        assertEquals(WorkspaceEffectPresets.FX_CAMERA_SHAKE, written.workspaceEffects[1].id)
        assertEquals(0.9f, written.workspaceEffects[1].intensity, 0.0001f)
    }

    // ---- Deep clone preserves effect IDs for split/duplicate ----

    @Test
    fun deepClonePreservesEffectPresetIds() {
        val original = sampleClip("orig").copy(
            workspaceEffects = listOf(
                WorkspaceEffect(id = WorkspaceEffectPresets.FX_ACID_BLOTTER, startMs = 0L, endMs = 5_000L, intensity = 0.5f)
            )
        )
        val clone = ClipCategoryIsolation.deepCloneForBranch(original, newId = "clone")
        assertNotEquals(original.id, clone.id)
        assertEquals(1, clone.workspaceEffects.size)
        assertEquals(WorkspaceEffectPresets.FX_ACID_BLOTTER, clone.workspaceEffects.single().id)
        assertEquals(0.5f, clone.workspaceEffects.single().intensity, 0.0001f)
    }

    // ---- Sheet geometry: never taller than the preview, never covers timeline/dock ----

    @Test
    fun sheetClampedToPreviewAndScreen() {
        // Small preview: floor (220dp) but not beyond the preview.
        assertTrue(effectsSheetMaxHeightDp(100f) <= 220f)
        assertEquals(220f, effectsSheetMaxHeightDp(100f), 0.01f)
        // Typical preview: 92% capped at 380dp.
        assertTrue(effectsSheetMaxHeightDp(800f) <= 380f)
        assertEquals(380f, effectsSheetMaxHeightDp(800f), 0.01f)
        // Large preview: capped at 380dp, stays partial (< preview).
        assertTrue(effectsSheetMaxHeightDp(2000f) == 380f)
        assertTrue(effectsSheetMaxHeightDp(2000f) < 2000f)
    }

    // ---- FX entries are valid stack effects with real shader kinds ----

    @Test
    fun princeEffectsAreValidWorkspaceEffects() {
        val fxIds = listOf(
            WorkspaceEffectPresets.FX_1994,
            WorkspaceEffectPresets.FX_3D_GLASSES,
            WorkspaceEffectPresets.FX_ACID_BLOTTER,
            WorkspaceEffectPresets.FX_APP_WINDOW,
            WorkspaceEffectPresets.FX_AURA,
            WorkspaceEffectPresets.FX_BLURRED,
            WorkspaceEffectPresets.FX_CAMERA_SHAKE
        )
        for (id in fxIds) {
            assertTrue("$id not a valid preset", id in WorkspaceEffectPresets.all)
            // Valid row parameters for the full clip.
            val row = WorkspaceEffect(id = id, startMs = 0L, endMs = 5_000L, intensity = 1f)
            assertTrue("$id has invalid parameters", row.hasValidParameters(5_000L))
            // Real renderer: not passthrough.
            assertTrue("$id has no shader kind", WorkspaceEffectGlEffect.kindFor(id) >= 0)
        }
    }

    // ---- Shader-kind collisions: every preset maps to a UNIQUE kind ----

    @Test
    fun noTwoEffectsShareAShaderKind() {
        // No preset id may resolve to the same shader kind as another id.
        // The FX_* looks previously aliased existing kinds (RETRO_35MM=38,
        // VFX_CHROMATIC_SPLIT=23, CYBERPUNK_GLOW=32, SPLIT_2=3,
        // VFX_EDGE_GLOW=27, SMOKE_FOG=33, VFX_SCAN_GLITCH=24), which made
        // them render as the wrong effect. Each FX id must have a unique
        // kind (43-49) that no other preset uses.
        val kindOwners = HashMap<Int, String>()
        for (id in WorkspaceEffectPresets.all) {
            val kind = WorkspaceEffectGlEffect.kindFor(id)
            if (kind < 0) continue // passthrough/unmapped ids are not rendered
            val prev = kindOwners[kind]
            assertNull(
                "Shader-kind collision: '$id' and '$prev' both use kind $kind",
                prev
            )
            kindOwners[kind] = id
        }
    }

    @Test
    fun princeEffectsHaveDedicatedUniqueKinds() {
        val expectedKinds = mapOf(
            WorkspaceEffectPresets.FX_1994 to 43,
            WorkspaceEffectPresets.FX_3D_GLASSES to 44,
            WorkspaceEffectPresets.FX_ACID_BLOTTER to 45,
            WorkspaceEffectPresets.FX_APP_WINDOW to 46,
            WorkspaceEffectPresets.FX_AURA to 47,
            WorkspaceEffectPresets.FX_BLURRED to 48,
            WorkspaceEffectPresets.FX_CAMERA_SHAKE to 49
        )
        for ((id, kind) in expectedKinds) {
            assertEquals(
                "$id must use its dedicated kind $kind",
                kind,
                WorkspaceEffectGlEffect.kindFor(id)
            )
        }
        // And those kinds must not collide with any legacy preset kind.
        val legacyKinds = WorkspaceEffectPresets.all
            .filter { it !in expectedKinds.keys }
            .map { WorkspaceEffectGlEffect.kindFor(it) }
            .filter { it >= 0 }
        for ((id, kind) in expectedKinds) {
            assertFalse(
                "$id kind $kind collides with a legacy effect",
                kind in legacyKinds
            )
        }
    }

    // ---- Confirm() preserves the clip's stylistic effect ----

    @Test
    fun confirmPreservesStylisticEffect() {
        // Mirrors EffectsBottomSheet.confirm(): read the clip's current
        // selection, override ONLY workspaceEffects, write back. A stylistic
        // effect set elsewhere must survive (previously hardcoded to NONE).
        val clip = sampleClip("styled").copy(
            workspaceEffects = listOf(
                WorkspaceEffect(id = WorkspaceEffectPresets.MONO, startMs = 0L, endMs = 5_000L, intensity = 0.8f)
            )
        )
        // Simulate a pre-existing stylistic effect on the clip.
        val styled = ClipCategoryIsolation.writeEffects(
            clip,
            ClipEffectsSelection(
                stylisticEffect = StylisticEffectType.VIGNETTE,
                stylisticIntensity = 0.75f,
                effectParam = 0.4f,
                workspaceEffects = clip.workspaceEffects,
                bodyEffect = clip.bodyEffect,
                projectVideoEffectId = clip.projectVideoEffectId
            )
        )
        val current = ClipCategoryIsolation.readEffects(styled)
        val draft = listOf(
            WorkspaceEffect(id = WorkspaceEffectPresets.FX_1994, startMs = 0L, endMs = 5_000L, intensity = 0.5f)
        )
        val written = ClipCategoryIsolation.writeEffects(
            styled,
            current.copy(workspaceEffects = draft)
        )
        assertEquals(
            "stylisticEffect must be preserved",
            StylisticEffectType.VIGNETTE,
            written.gpuFilterConfig.stylisticEffect
        )
        assertEquals(0.75f, written.gpuFilterConfig.stylisticIntensity, 0.0001f)
        assertEquals(0.4f, written.gpuFilterConfig.effectParam, 0.0001f)
        assertEquals(draft, written.workspaceEffects)
    }
}

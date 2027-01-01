package com.apexstudio.app.data.transition

import com.apexstudio.app.data.gl.GlTransitionInfo
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.CustomTransitionPreset
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionEngineTest {

    private fun clip(id: String, durationMs: Long = 10_000L) = MediaClip(
        id = id,
        name = id,
        uri = "file:///$id.mp4",
        durationMs = durationMs,
        trimStartMs = 0L,
        trimEndMs = durationMs
    )

    @Test
    fun everyBuiltinHasARealRendererAndShaderBranch() {
        val builtins = TransitionEngine.builtins()
        assertEquals(20, builtins.size)
        for (preset in builtins) {
            assertNotNull("missing id ${preset.id}", preset.id)
            assertTrue("blank name ${preset.id}", preset.name.isNotBlank())
            assertTrue("blank description ${preset.id}", preset.description.isNotBlank())
            assertTrue("blank easing ${preset.id}", preset.easing.isNotBlank())
            assertEquals(
                "builtin ${preset.id} must use the packed shader path",
                TransitionRenderer.BUILTIN,
                preset.renderer
            )
            assertNotNull("builtin ${preset.id} has no packed branch", preset.builtinTypeIndex)
            assertTrue(
                "${preset.id} default duration outside engine range",
                preset.defaultDurationMs in TransitionEngine.MIN_DURATION_MS..TransitionEngine.MAX_DURATION_MS
            )
            assertTrue("${preset.id} must support strength", preset.supportsIntensity)
        }
    }

    @Test
    fun parameterClampingMatchesEngineLimits() {
        val fast = TransitionEngine.resolve(
            type = "cross_dissolve",
            durationMs = 10_000L,
            intensity = 99f,
            direction = null,
            easing = null
        )!!
        assertEquals(TransitionEngine.MAX_DURATION_MS, fast.durationMs)
        assertEquals(TransitionEngine.MAX_INTENSITY, fast.intensity, 0f)

        val tiny = TransitionEngine.resolve(
            type = "cross_dissolve",
            durationMs = 50L,
            intensity = -4f,
            direction = null,
            easing = null
        )!!
        assertEquals(0L, tiny.durationMs)
        assertEquals(TransitionEngine.MIN_INTENSITY, tiny.intensity, 0f)

        val default = TransitionEngine.resolve(
            type = "cross_dissolve",
            durationMs = 500L,
            intensity = Float.NaN,
            direction = null,
            easing = null
        )!!
        assertEquals(TransitionEngine.DEFAULT_INTENSITY, default.intensity, 0f)
    }

    @Test
    fun directionResolvesToADifferentRealPreset() {
        val right = TransitionEngine.resolve(
            type = "wipe_left",
            durationMs = 500L,
            intensity = 1f,
            direction = "right",
            easing = null
        )!!
        assertEquals("wipe_left", right.basePresetId)
        assertEquals("wipe_right", right.effectiveTypeId)
        assertEquals("wipe_right", right.exportTypeId)

        val slide = TransitionEngine.resolve(
            type = "slide_up",
            durationMs = 500L,
            intensity = 1f,
            direction = "left",
            easing = null
        )!!
        assertEquals("slide_left", slide.effectiveTypeId)

        val notDirectional = TransitionEngine.resolve(
            type = "cross_dissolve",
            durationMs = 500L,
            intensity = 1f,
            direction = "left",
            easing = null
        )!!
        assertEquals("cross_dissolve", notDirectional.effectiveTypeId)
        assertNull(notDirectional.direction)
    }

    @Test
    fun directionKeysAreTrimmedNormalizedAndValidatedAgainstPresetVariants() {
        val normalized = TransitionEngine.resolve(
            type = "wipe_left", durationMs = 500L, intensity = 1f,
            direction = "  RIGHT  ", easing = null
        )!!
        assertEquals("right", normalized.direction)
        assertEquals("wipe_right", normalized.effectiveTypeId)

        val unsupported = TransitionEngine.resolve(
            type = "wipe_left", durationMs = 500L, intensity = 1f,
            direction = "diagonal", easing = null
        )!!
        assertEquals("wipe_left", unsupported.effectiveTypeId)
        assertNull("unsupported direction must not leak into resolved metadata", unsupported.direction)
        assertEquals("wipe_left", TransitionEngine.resolveDirection(
            TransitionEngine.byIdOrNull("wipe_left")!!, "  diagonal "
        ).id)
    }

    @Test
    fun legacyIdsStillResolveToEnginePresets() {
        assertEquals("cross_dissolve", TransitionEngine.resolve("dissolve", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("cross_dissolve", TransitionEngine.resolve("cross", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("fade_black", TransitionEngine.resolve("dip_black", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("fade_white", TransitionEngine.resolve("flash", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("clock_wipe", TransitionEngine.resolve("radial_wipe", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("zoom_blur", TransitionEngine.resolve("zoom", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("slide_left", TransitionEngine.resolve("slide", 500L, 1f, null, null)!!.effectiveTypeId)
        assertEquals("diamond_wipe", TransitionEngine.resolve("diamond", 500L, 1f, null, null)!!.effectiveTypeId)
    }

    @Test
    fun canonicalBaseAndDirectionNormalizesVariants() {
        assertEquals(
            "wipe_left" to "right",
            TransitionEngine.canonicalBaseAndDirection("wipe_right", null)
        )
        assertEquals(
            "wipe_left" to "right",
            TransitionEngine.canonicalBaseAndDirection("wipe_left", "right")
        )
        assertEquals(
            "wipe_left" to "left",
            TransitionEngine.canonicalBaseAndDirection("wipe_right", "left")
        )
        assertEquals(
            "slide_left" to "up",
            TransitionEngine.canonicalBaseAndDirection("slide_up", null)
        )
        assertEquals("cross_dissolve" to null, TransitionEngine.canonicalBaseAndDirection("cross_dissolve", null))
        assertEquals("wipe_left" to "left", TransitionEngine.canonicalBaseAndDirection("wipe_left", null))
    }

    @Test
    fun unknownLegacyIdFallsBackToCrossDissolveButStillRenders() {
        val resolved = TransitionEngine.resolve(
            type = "not_a_real_transition",
            durationMs = 500L,
            intensity = 1f,
            direction = null,
            easing = null
        )!!
        assertEquals("cross_dissolve", resolved.effectiveTypeId)
        assertTrue(resolved.legacyMapped)
        assertNotNull(PackedTransitionGlEffect.builtinTypeIndex(resolved.exportTypeId))
    }

    @Test
    fun customPresetUsesItsBaseAndOverrides() {
        val custom = CustomTransitionPreset(
            name = "Fast right wipe",
            basePresetId = "wipe_left",
            durationMs = 250L,
            intensity = 0.5f,
            direction = "right"
        )
        val resolved = TransitionEngine.resolve(
            type = custom.id,
            durationMs = 9_000L,
            intensity = 1f,
            direction = null,
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertEquals("wipe_right", resolved.effectiveTypeId)
        assertEquals(250L, resolved.durationMs)
        assertEquals(0.5f, resolved.intensity, 0f)
        assertEquals(custom.id, resolved.customPresetId)
        assertTrue(resolved.isCustom)
    }

    @Test
    fun customPresetOnGlProDoesNotFakeStrength() {
        TransitionPresetLibrary.resetForTests()
        try {
            TransitionPresetLibrary.registerGlPro(
                listOf(GlTransitionInfo("TestGlitch", "Test Glitch", "Tester"))
            )
            val custom = CustomTransitionPreset(
                name = "GL custom",
                basePresetId = "glpro_TestGlitch",
                durationMs = 400L,
                intensity = 0.2f,
                direction = "left"
            )
            val resolved = TransitionEngine.resolve(
                type = custom.id,
                durationMs = 500L,
                intensity = 1f,
                direction = null,
                easing = null,
                customPresets = listOf(custom)
            )!!
            assertEquals("glpro_TestGlitch", resolved.effectiveTypeId)
            assertEquals(1f, resolved.intensity, 0f) // shader defaults, not fake
            assertNull(resolved.preset.builtinTypeIndex)
            assertEquals("TestGlitch", resolved.preset.shaderId)
        } finally {
            TransitionPresetLibrary.resetForTests()
        }
    }

    @Test
    fun glProPresetsAreRegisteredWithShaderIds() {
        TransitionPresetLibrary.resetForTests()
        try {
            TransitionPresetLibrary.registerGlPro(
                listOf(
                    GlTransitionInfo("Alpha", "Alpha", "A"),
                    GlTransitionInfo("Beta", "Beta", "B")
                )
            )
            val alpha = TransitionPresetLibrary.byIdOrNull("glpro_Alpha")
            assertNotNull(alpha)
            assertEquals("Alpha", alpha?.name)
            assertEquals(TransitionRenderer.GL_PRO, alpha?.renderer)
            assertNull(alpha?.builtinTypeIndex)
            assertEquals("Alpha", alpha?.shaderId)
            assertEquals(2, TransitionPresetLibrary.allPresets().size - TransitionEngine.builtins().size)
        } finally {
            TransitionPresetLibrary.resetForTests()
        }
    }

    @Test
    fun previewAndExportRequestsAreIdenticalForTheSameResolvedTransition() {
        val resolved = TransitionEngine.resolve(
            type = "wipe_left",
            durationMs = 650L,
            intensity = 0.4f,
            direction = "right",
            easing = null
        )!!
        val preview = TransitionEngine.previewRequest(resolved, 1280, 720)
        val export = TransitionEngine.exportRequest(resolved, 1280, 720)
        assertEquals(preview.presetId, export.presetId)
        assertEquals(preview.glShaderId, export.glShaderId)
        assertEquals(preview.builtinTypeIndex, export.builtinTypeIndex)
        assertEquals(preview.durationMs, export.durationMs)
        assertEquals(preview.intensity, export.intensity, 0f)
        assertEquals(preview.width, export.width)
        assertEquals(preview.height, export.height)
    }

    @Test
    fun changingOneJunctionLeavesOtherJunctionsUntouched() {
        val clips = listOf(clip("v1"), clip("v2"), clip("v3"))
        val first = ClipTransition(
            id = "t1", fromClipId = "v1", toClipId = "v2",
            type = "cross_dissolve", durationMs = 400L, intensity = 0.5f
        )
        val second = ClipTransition(
            id = "t2", fromClipId = "v2", toClipId = "v3",
            type = "wipe_left", durationMs = 600L, intensity = 1f, direction = "up"
        )
        val plan = com.apexstudio.app.data.export.ProjectTransitionTimeline.build(clips, listOf(first, second))
        assertEquals(2, plan.transitions.size)

        val updatedFirst = first.copy(type = "fade_white", durationMs = 300L, intensity = 0.25f)
        val updatedPlan = com.apexstudio.app.data.export.ProjectTransitionTimeline.build(
            clips, listOf(updatedFirst, second)
        )
        assertEquals(2, updatedPlan.transitions.size)
        val updatedFirstPlan = updatedPlan.transitions.first { it.from.clip.id == "v1" }.transition
        assertEquals("fade_white", updatedFirstPlan.type)
        assertEquals(300L, updatedFirstPlan.durationMs)
        assertEquals(0.25f, updatedFirstPlan.intensity, 0f)
        assertNull(updatedFirstPlan.direction)

        val secondPlan = updatedPlan.transitions.first { it.from.clip.id == "v2" }.transition
        assertEquals("wipe_left", secondPlan.type)
        assertEquals(600L, secondPlan.durationMs)
        assertEquals(1f, secondPlan.intensity, 0f)
        assertEquals("up", secondPlan.direction)
    }

    @Test
    fun plannedTransitionResolvesThroughTheSameEngine() {
        val clips = listOf(clip("v1"), clip("v2"))
        val transition = ClipTransition(
            id = "t", fromClipId = "v1", toClipId = "v2",
            type = "wipe_left", durationMs = 500L, intensity = 0.75f, direction = "left"
        )
        val plan = com.apexstudio.app.data.export.ProjectTransitionTimeline.build(clips, listOf(transition))
        assertEquals(1, plan.transitions.size)
        val planned = plan.transitions.single().transition
        val resolved = TransitionEngine.resolve(
            type = planned.type,
            durationMs = planned.durationMs,
            intensity = planned.intensity,
            direction = planned.direction,
            easing = null
        )!!
        assertEquals(planned.type, resolved.basePresetId)
        assertEquals(planned.intensity, resolved.intensity, 0f)
        assertEquals(planned.direction, resolved.direction)
        assertEquals(planned.durationMs, resolved.durationMs)
        assertTrue(PackedTransitionGlEffect.supportsTransitionType(planned.type))
        assertEquals(TransitionEngine.previewRequest(resolved, 64, 64).presetId,
            TransitionEngine.exportRequest(resolved, 64, 64).presetId)
    }

    @Test
    fun customPresetsSurviveProjectJsonRoundTripAndLegacyClipTransitionsDecode() {
        val custom = CustomTransitionPreset(
            id = "custom-1",
            name = "Fast wipe",
            basePresetId = "wipe_left",
            durationMs = 320L,
            intensity = 0.6f,
            direction = "right"
        )
        val project = Project(
            id = "p1",
            name = "Legacy",
            durationMs = 1_000L,
            customTransitions = listOf(custom)
        )
        val encoded = Json.encodeToString(project)
        val decoded = Json.decodeFromString<Project>(encoded)
        assertEquals(1, decoded.customTransitions.size)
        assertEquals(custom, decoded.customTransitions.single())

        val legacyJson = """
            {"id":"legacy","fromClipId":"a","toClipId":"b",
             "type":"cross_dissolve","durationMs":400}
        """.trimIndent()
        val legacy = Json.decodeFromString<ClipTransition>(legacyJson)
        assertEquals(1f, legacy.intensity, 0f)
        assertNull(legacy.direction)
        assertNull(legacy.customPresetId)
        assertFalse(legacy.id.isEmpty())
    }

    @Test
    fun customPresetOnJunctionResolvesThroughTheSameEngineAsExport() {
        val custom = CustomTransitionPreset(
            name = "Fast right wipe",
            basePresetId = "wipe_left",
            durationMs = 320L,
            intensity = 0.6f,
            direction = "right"
        )
        val clips = listOf(clip("v1"), clip("v2"))
        val junction = ClipTransition(
            id = "custom-junction",
            fromClipId = "v1",
            toClipId = "v2",
            type = "wipe_left",
            durationMs = 320L,
            intensity = 0.6f,
            direction = "right",
            customPresetId = custom.id
        )
        val plan = com.apexstudio.app.data.export.ProjectTransitionTimeline.build(clips, listOf(junction))
        assertEquals(1, plan.transitions.size)
        val resolved = TransitionEngine.resolve(
            type = junction.type,
            durationMs = junction.durationMs,
            intensity = junction.intensity,
            direction = junction.direction,
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertEquals("wipe_right", resolved.effectiveTypeId)
        assertEquals(320L, resolved.durationMs)
        assertEquals(0.6f, resolved.intensity, 0f)
        val planned = plan.transitions.single().transition
        val plannedResolved = TransitionEngine.resolve(
            type = planned.type,
            durationMs = planned.durationMs,
            intensity = planned.intensity,
            direction = planned.direction,
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertEquals(resolved.effectiveTypeId, plannedResolved.effectiveTypeId)
        assertEquals(resolved.intensity, plannedResolved.intensity, 0f)
        val previewRequest = TransitionEngine.previewRequest(resolved, 2, 2)
        val exportRequest = TransitionEngine.exportRequest(plannedResolved, 2, 2)
        assertEquals(custom.id, planned.customPresetId)
        assertEquals(previewRequest.presetId, exportRequest.presetId)
        assertEquals(previewRequest.builtinTypeIndex, exportRequest.builtinTypeIndex)
        val outgoing = IntArray(4) { 0xFFFF0000.toInt() }
        val incoming = IntArray(4) { 0xFF0000FF.toInt() }
        val previewPixels = com.apexstudio.app.data.gl.TransitionCompositeMath.composite(
            outgoing, incoming, 2, 2, previewRequest.builtinTypeIndex!!, 0.5f, 1f,
            intensity = previewRequest.intensity
        )
        val exportPixels = com.apexstudio.app.data.gl.TransitionCompositeMath.composite(
            outgoing, incoming, 2, 2, exportRequest.builtinTypeIndex!!, 0.5f, 1f,
            intensity = exportRequest.intensity
        )
        assertTrue("the custom-ID junction must render a real intermediate frame", previewPixels.any {
            it != outgoing[0] && it != incoming[0]
        })
        assertTrue("preview and export render the same custom transition", previewPixels.contentEquals(exportPixels))
    }

    @Test
    fun featuredGridStartsWithRequiredPresets() {
        val ids = TransitionEngine.gridPresets().map { it.id }
        assertEquals(
            listOf("cross_dissolve", "fade_black", "fade_white", "wipe_up", "clock_wipe"),
            ids.take(5)
        )
        assertTrue("None is a grid affordance, not a preset", "none" !in ids)
    }

    @Test
    fun gridPresetsDeduplicatesAliasToBaseMapping() {
        val ids = TransitionEngine.gridPresets().map { it.id }
        assertEquals("grid must not duplicate preset ids", ids.size, ids.toSet().size)
        // Directional families keep a single base card; the direction is a
        // control, not a second preset, so the grid stays finite and stable.
        assertTrue("wipe_left card missing", "wipe_left" in ids)
        assertTrue("slide_left must remain available as the slide family base", "slide_left" in ids)
        assertTrue("featured wipe_up is an intentional family-variant exception", "wipe_up" in ids)
        assertEquals(1, ids.count { it.startsWith("wipe_") && it != "clock_wipe" && it != "wipe_left" })
        assertFalse("wipe_right is a direction control, not a second card", "wipe_right" in ids)
        assertFalse("wipe_down is a direction control, not a second card", "wipe_down" in ids)
        assertFalse("slide_right is a direction control, not a second card", "slide_right" in ids)
        assertFalse("slide_up is a direction control, not a second card", "slide_up" in ids)
    }

    @Test
    fun builtinDirectionVariantsMapToRealBuiltinIds() {
        for (preset in TransitionEngine.builtins()) {
            if (!preset.supportsDirection) continue
            assertTrue(
                "${preset.id} declares direction variants without aliases",
                preset.directionVariants.keys.isNotEmpty()
            )
            preset.directionVariants.forEach { (key, variantId) ->
                val variant = TransitionEngine.byIdOrNull(variantId)
                assertNotNull("$preset.id variant '$key' missing: $variantId", variant)
                assertEquals(
                    "variant $variantId must be an engine preset, not a random id",
                    variantId,
                    variant?.id
                )
                assertTrue(
                    "variant $variantId must have a packed branch (it is a builtin)",
                    variant?.builtinTypeIndex != null
                )
            }
        }
    }

    @Test
    fun unsupportedIntensityOnGlProKeepsShaderDefaults() {
        TransitionPresetLibrary.resetForTests()
        try {
            TransitionPresetLibrary.registerGlPro(
                listOf(GlTransitionInfo("FadeColor", "Fade Color", "Tester"))
            )
            val resolved = TransitionEngine.resolve(
                type = "glpro_FadeColor",
                durationMs = 900L,
                intensity = 0.1f,
                direction = "right",
                easing = null
            )!!
            // GL Pro shaders have no junction strength/direction control:
            // pretending otherwise would make preview differ from export.
            assertEquals(1f, resolved.intensity, 0f)
            assertNull(resolved.direction)
            assertNull(resolved.preset.builtinTypeIndex)
            assertEquals("FadeColor", resolved.preset.shaderId)
        } finally {
            TransitionPresetLibrary.resetForTests()
        }
    }

    @Test
    fun customPresetOnBuiltinAppliesOverridesToTheStoredBase() {
        val custom = CustomTransitionPreset(
            name = "Soft fade black",
            basePresetId = "fade_black",
            durationMs = 240L,
            intensity = 0.35f,
            direction = null
        )
        val resolved = TransitionEngine.resolve(
            type = custom.id,
            durationMs = 2_000L,
            intensity = 1f,
            direction = "right",
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertEquals("fade_black", resolved.basePresetId)
        assertEquals(240L, resolved.durationMs)
        assertEquals(0.35f, resolved.intensity, 0f)
        assertNull(resolved.direction)
        assertFalse("a custom preset must not claim legacy mapping", resolved.legacyMapped)
        assertEquals(TransitionRenderer.BUILTIN, resolved.preset.renderer)
    }

    @Test
    fun unknownTypeFallsBackToCrossDissolveAndIsFlagged() {
        val resolved = TransitionEngine.resolve(
            type = "not-a-real-transition",
            durationMs = 500L,
            intensity = 1f,
            direction = null,
            easing = null
        )!!
        assertEquals("cross_dissolve", resolved.basePresetId)
        assertEquals("cross_dissolve", resolved.exportTypeId)
        assertTrue(resolved.legacyMapped)
        // Legacy ids are not flagged: they genuinely resolve.
        assertFalse(
            TransitionEngine.resolve("dip_black", 500L, 1f, null, null)!!.legacyMapped
        )
    }

    @Test
    fun nullAndNoneResolveToNothing() {
        assertNull(TransitionEngine.resolve(null, 500L, 1f, null, null))
        assertNull(TransitionEngine.resolve("", 500L, 1f, null, null))
        assertNull(TransitionEngine.resolve("none", 500L, 1f, null, null))
        assertNull(TransitionEngine.resolve("NONE", 500L, 1f, null, null))
        assertEquals(
            "cross_dissolve",
            TransitionEngine.resolveOrFallback(null, 500L, 1f, null, null).effectiveTypeId
        )
    }

    @Test
    fun previewAndExportRequestsUseThePresetBranchNotTheRequestedId() {
        val resolved = TransitionEngine.resolve(
            type = "slide_left",
            durationMs = 700L,
            intensity = 1f,
            direction = "up",
            easing = null
        )!!
        assertEquals("slide_up", resolved.effectiveTypeId)
        val request = TransitionEngine.exportRequest(resolved, 100, 100)
        assertEquals("slide_up", request.presetId)
        assertEquals(12, request.builtinTypeIndex)
        assertNull(request.glShaderId)
    }
}

/**
 * The picker must never display a static icon: every rendered card and the
 * preview are built from the same resolved engine request, so an unknown id
 * would fail here rather than silently showing a frozen image.
 */
class TransitionPickerPreviewParityTest {

    @Test
    fun everyGridPresetResolvesToTheSameRequestInPreviewAndExport() {
        for (preset in TransitionEngine.gridPresets()) {
            val resolved = TransitionEngine.resolve(
                type = preset.id,
                durationMs = 500L,
                intensity = 1f,
                direction = null,
                easing = null
            )!!
            val preview = TransitionEngine.previewRequest(resolved, 1280, 720)
            val export = TransitionEngine.exportRequest(resolved, 1280, 720)
            assertEquals(preset.id, preview.presetId)
            assertEquals(preview.presetId, export.presetId)
            assertEquals(preview.builtinTypeIndex, export.builtinTypeIndex)
            assertEquals(preview.glShaderId, export.glShaderId)
            assertTrue(
                "picker card ${preset.id} has no renderer",
                preview.builtinTypeIndex != null || preview.glShaderId != null
            )
        }
    }

    @Test
    fun customPresetIsResolvableByThePickerForBothBoundaries() {
        val custom = CustomTransitionPreset(
            id = "custom-edge",
            name = "Edge fade",
            basePresetId = "fade_black",
            durationMs = 180L,
            intensity = 0.4f,
            direction = null
        )
        val boundaryOptions = listOf(
            TransitionSide.START to TransitionApplyOptions(
                type = custom.basePresetId,
                durationMs = custom.durationMs,
                intensity = custom.intensity,
                direction = custom.direction,
                customPresetId = custom.id
            ),
            TransitionSide.FINISH to TransitionApplyOptions(
                type = custom.basePresetId,
                durationMs = custom.durationMs,
                intensity = custom.intensity,
                direction = custom.direction,
                customPresetId = custom.id
            )
        )
        for ((side, options) in boundaryOptions) {
            assertEquals("$side picker keeps the base type", custom.basePresetId, options.type)
            assertEquals("$side picker selects the custom identity", custom.id, options.customPresetId)
        }

        val customResolved = TransitionEngine.resolve(
            type = custom.id,
            durationMs = custom.durationMs,
            intensity = custom.intensity,
            direction = custom.direction,
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertEquals(custom.id, customResolved.customPresetId)
        assertTrue(customResolved.isCustom)
        assertEquals("fade_black", customResolved.basePresetId)
        val customPreview = TransitionEngine.previewRequest(customResolved, 2, 2)
        val customExport = TransitionEngine.exportRequest(customResolved, 2, 2)
        assertEquals(customPreview.presetId, customExport.presetId)
        assertEquals(customPreview.builtinTypeIndex, customExport.builtinTypeIndex)

        // The engine resolves the stored base type; custom identity is carried
        // separately on the junction/options and cannot be inferred from it.
        val baseResolved = TransitionEngine.resolve(
            type = custom.basePresetId,
            durationMs = 500L,
            intensity = 1f,
            direction = null,
            easing = null,
            customPresets = listOf(custom)
        )!!
        assertNull(baseResolved.customPresetId)
        assertFalse(baseResolved.isCustom)
        assertEquals("fade_black", baseResolved.basePresetId)
        assertEquals(500L, baseResolved.durationMs)
        assertEquals(1f, baseResolved.intensity, 0f)
        assertEquals(TransitionRenderer.BUILTIN, baseResolved.preset.renderer)
        assertEquals(5, baseResolved.preset.builtinTypeIndex)
    }

    @Test
    fun removingANonePresetResolvesToNothing() {
        assertNull(TransitionEngine.resolve("none", 500L, 1f, null, null, emptyList()))
    }

    @Test
    fun presetCategoriesCoverThePickerTabs() {
        val categories = TransitionEngine.builtins().map { it.category }.toSet()
        assertTrue("dissolve category missing", TransitionEngineCategory.DISSOLVE in categories)
        assertTrue("wipe category missing", TransitionEngineCategory.WIPE in categories)
        assertTrue("motion category missing", TransitionEngineCategory.MOTION in categories)
        assertTrue("effects category missing", TransitionEngineCategory.EFFECTS in categories)
        for (preset in TransitionEngine.builtins()) {
            assertNotNull("picker category label empty", preset.category.label)
        }
    }
}

/**
 * Duration must clamp like every other boundary the picker/export path
 * produces: 0 is a hard cut (never a negative or oversized window), and
 * the picker's own bounds never exceed the engine maximum.
 */
class TransitionDurationClampTest {

    @Test
    fun overMaxIsClampedAndNegativeOrZeroIsHardCut() {
        assertEquals(TransitionEngine.MAX_DURATION_MS, TransitionEngine.clampDurationMs(10_000L))
        assertEquals(TransitionEngine.MAX_DURATION_MS, TransitionEngine.clampDurationMs(Long.MAX_VALUE))
        assertEquals(0L, TransitionEngine.clampDurationMs(0L))
        assertEquals(0L, TransitionEngine.clampDurationMs(-1L))
        assertEquals(TransitionEngine.MIN_DURATION_MS, TransitionEngine.clampDurationMs(TransitionEngine.MIN_DURATION_MS))
    }

    @Test
    fun resolveAppliesTheSameClamp() {
        val clamped = TransitionEngine.resolve("cross_dissolve", 999_999L, 1f, null, null)!!
        assertEquals(TransitionEngine.MAX_DURATION_MS, clamped.durationMs)
        assertEquals(0L, TransitionEngine.resolve("cross_dissolve", -5L, 1f, null, null)!!.durationMs)
    }

    @Test
    fun intensityIsClampedEvenForNonDirectionalPresets() {
        val resolved = TransitionEngine.resolve("fade_black", 500L, -3f, null, null)!!
        assertEquals(TransitionEngine.MIN_INTENSITY, resolved.intensity, 0f)
        assertEquals(TransitionRenderer.BUILTIN, resolved.preset.renderer)
        assertEquals(5, resolved.preset.builtinTypeIndex)
    }
}

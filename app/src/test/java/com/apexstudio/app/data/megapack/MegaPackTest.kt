package com.apexstudio.app.data.megapack

import com.apexstudio.app.data.animation.FilterAnimationTemplate
import com.apexstudio.app.data.effect.VideoCropPreset
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.text.TextStyleGallery
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.TransitionLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MegaPackTest {

    // Floors sit a few presets below the shipped counts so small
    // catalogue edits don't churn this test; raise a floor when its
    // category grows materially.
    @Test
    fun catalogueMeetsCategoryFloors() {
        val counts = MegaPack.counts()
        assertTrue("shakes >= 40", (counts[MegaCategory.SHAKES] ?: 0) >= 40)
        assertTrue("ccs >= 40", (counts[MegaCategory.CCS] ?: 0) >= 40)
        assertTrue("effects >= 40", (counts[MegaCategory.EFFECTS] ?: 0) >= 40)
        assertTrue("transitions >= 40", (counts[MegaCategory.TRANSITIONS] ?: 0) >= 40)
        assertTrue("texts >= 24", (counts[MegaCategory.TEXTS] ?: 0) >= 24)
        assertTrue("frames >= 24", (counts[MegaCategory.FRAMES] ?: 0) >= 24)
    }

    @Test
    fun presetIdsAreUnique() {
        val ids = MegaPack.presets.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyPresetIsReal() {
        for (p in MegaPack.presets) {
            val parts = listOf(
                p.hasTransformKeyframes, p.grade != null, p.fxId != null,
                p.transitionId != null, p.textStyleId != null, p.framePresetId != null
            ).count { it }
            assertTrue("${p.id} carries at least one payload", parts >= 1)
        }
    }

    @Test
    fun referencedEnginesExist() {
        for (p in MegaPack.presets) {
            p.fxId?.let { assertNotNull("fx $it", FxPreset.byId(it)) }
            p.filterAnimationId?.let { assertNotNull("anim $it", FilterAnimationTemplate.byId(it)) }
            p.transitionId?.let { id ->
                // Two real render contracts, mirroring
                // PackedTransitionGlEffect.supportsTransitionType: the
                // static builtin library, or a bundled packed shader
                // (`glpro_<shaderId>`, rendered by GlTransitionAdapterEffect
                // from the verified assets manifest).
                val builtin = TransitionLibrary.transitions.firstOrNull { it.id == id }
                val packed = id.startsWith("glpro_") &&
                    id.removePrefix("glpro_") in
                    com.apexstudio.app.data.gl.BundledPackedTransitionIds.all
                assertTrue("transition $id", builtin != null || packed)
            }
            p.textStyleId?.let { assertNotNull("style $it", TextStyleGallery.find(it)) }
            p.framePresetId?.let { assertNotNull("frame $it", VideoCropPreset.byId(it)) }
        }
    }

    @Test
    fun shakesStartAndEndAtRest() {
        for (p in MegaPack.byCategory(MegaCategory.SHAKES)) {
            assertTrue(p.hasTransformKeyframes)
            val track = p.toKeyframeTrack(startMs = 1_000L, spanMs = p.durationMs)
            val first = track.keyframes.first()
            val last = track.keyframes.last()
            assertEquals(1_000L, first.timeMs)
            assertEquals(1_000L + p.durationMs, last.timeMs)
            assertEquals(0f, first.translateX, 0.0001f)
            assertEquals(0f, first.translateY, 0.0001f)
            assertEquals(0f, last.translateX, 0.0001f)
            assertEquals(0f, last.translateY, 0.0001f)
            assertEquals(1f, last.scale, 0.0001f)
        }
    }

    @Test
    fun trackRebaseScalesToSpan() {
        val p = MegaPack.byId("shk_quake_vertical")!!
        val track = p.toKeyframeTrack(startMs = 500L, spanMs = 450L)
        assertEquals(500L, track.keyframes.first().timeMs)
        assertEquals(950L, track.keyframes.last().timeMs)
        // sorted, strictly non-decreasing times
        val times = track.keyframes.map { it.timeMs }
        assertEquals(times.sorted(), times)
    }

    @Test
    fun gradesStayInDeltaRanges() {
        for (p in MegaPack.byCategory(MegaCategory.CCS)) {
            val g = p.grade!!
            assertTrue(g.brightness in -1f..1f)
            assertTrue(g.contrast in -1f..1f)
            assertTrue(g.saturation in -1f..1f)
            assertTrue(g.highlights in -1f..1f)
            assertTrue(g.shadows in -1f..1f)
            assertTrue(g.warmth in -1f..1f)
            assertTrue(g.tint in -1f..1f)
        }
    }

    @Test
    fun searchMatchesNameAndCategory() {
        assertTrue(MegaPack.search("noir").any { it.id == "cc_noir" })
        assertTrue(MegaPack.search("shakes").all { it.category == MegaCategory.SHAKES })
        assertEquals(MegaPack.presets.size, MegaPack.search("").size)
        assertTrue(MegaPack.search("zzzz").isEmpty())
    }

    @Test
    fun shippedKeyframesStayWithinPresetDuration() {
        for (p in MegaPack.presets) {
            for (k in p.keyframes) {
                assertTrue(
                    "${p.id} keyframe at ${k.timeMs}ms exceeds durationMs ${p.durationMs}",
                    k.timeMs in 0..p.durationMs
                )
            }
        }
    }

    @Test
    fun shippedCurveNamesAreValid() {
        for (p in MegaPack.presets) {
            for (k in p.keyframes) {
                assertTrue(
                    "${p.id} uses unknown curve '${k.curve}'",
                    runCatching { KeyframeCurve.valueOf(k.curve) }.isSuccess
                )
            }
        }
    }

    @Test
    fun presetFileRoundTrips() {
        val file = ApexPresetFile(presets = MegaPack.presets.take(3))
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val text = json.encodeToString(ApexPresetFile.serializer(), file)
        val back = json.decodeFromString(ApexPresetFile.serializer(), text)
        assertEquals(file.presets.map { it.id }, back.presets.map { it.id })
        assertEquals("apexpreset", back.format)
    }

    @Test
    fun everyPresetHasAnImageThumbnailPlan() {
        // Round 2: every tile is a real image thumbnail, so every
        // shipped preset must resolve to a concrete treatment and
        // the treatment must match its payload family.
        for (p in MegaPack.presets) {
            val plan = MegaThumbPlans.planFor(p)
            when (p.category) {
                MegaCategory.CCS ->
                    assertEquals("${p.id}", MegaThumbTreatment.GRADE, plan.treatment)
                MegaCategory.SHAKES -> {
                    assertEquals("${p.id}", MegaThumbTreatment.MOTION_GHOST, plan.treatment)
                    assertNotNull("${p.id} peak keyframe", plan.peakKeyframe)
                }
                MegaCategory.EFFECTS ->
                    assertTrue("${p.id} fx treatment", plan.treatment.name.startsWith("FX_"))
                MegaCategory.TRANSITIONS ->
                    assertTrue(
                        "${p.id} transition treatment",
                        plan.treatment.name.startsWith("TRANSITION_")
                    )
                MegaCategory.TEXTS ->
                    assertEquals("${p.id}", MegaThumbTreatment.TEXT_STYLE, plan.treatment)
                MegaCategory.FRAMES ->
                    assertEquals("${p.id}", MegaThumbTreatment.FRAME_WINDOW, plan.treatment)
            }
        }
    }

    @Test
    fun thumbnailCacheIsBoundedWellBelowFullCatalogue() {
        val perTile = MegaThumbPlans.thumbBytes()
        assertEquals(320 * 180 * 4, perTile)
        // The LRU cap holds a couple of grid screens, never all 231.
        val residentTiles = MegaThumbPlans.CACHE_MAX_BYTES / perTile
        assertTrue("resident tiles $residentTiles >= 24", residentTiles >= 24)
        assertTrue(
            "resident tiles $residentTiles < catalogue ${MegaPack.presets.size}",
            residentTiles < MegaPack.presets.size
        )
        assertNotEquals(
            MegaThumbPlans.cacheKey("cc_noir", "clipA@3"),
            MegaThumbPlans.cacheKey("cc_noir", "clipB@3")
        )
    }

    @Test
    fun shakeThumbnailPeaksAtLargestDisplacement() {
        val p = MegaPack.byId("shk_impact_hit")!!
        val plan = MegaThumbPlans.planFor(p)
        // The 60ms jolt (x=0.14, y=0.10) is the peak, not a rest key.
        assertEquals(60L, plan.peakKeyframe!!.timeMs)
    }
}

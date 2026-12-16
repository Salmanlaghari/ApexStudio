package com.apexstudio.app.domain.model

import com.apexstudio.app.data.effect.WorkspaceEffectGlEffect
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dash Magnifier: a real ranged stack effect (kind 41 in the shared
 * preview/export shader) with four manual controls and a purple timeline
 * segment. These tests pin the model, segment math and shader wiring;
 * pixel behaviour is covered by scripts/verify-workspace-shaders.py on
 * host GLES, and the phone test is Prince's.
 */
class DashMagnifierTest {

    private fun clip(
        id: String = "c1",
        durationMs: Long = 20_000L,
        trimStartMs: Long = 2_000L,
        trimEndMs: Long = 18_000L,
        speedMultiplier: Float = 1f,
        effects: List<WorkspaceEffect> = emptyList()
    ) = MediaClip(
        id = id,
        name = id,
        uri = "file:///tmp/$id.mp4",
        durationMs = durationMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
        speedMultiplier = speedMultiplier,
        workspaceEffects = effects
    )

    @Test
    fun dashIsRealStackableEffectWithShaderBranchAndCatalogRow() {
        val id = WorkspaceEffectPresets.DASH_MAGNIFIER
        assertEquals("dash_magnifier", id)
        assertEquals("Dash Magnifier", WorkspaceEffectPresets.label(id))
        assertTrue(id in WorkspaceEffectPresets.all)
        assertEquals(41, WorkspaceEffectGlEffect.kindFor(id))
        val shader = WorkspaceEffectGlEffect.fragmentShaderSource()
        assertTrue(shader.contains("uKind < 41.5"))
        assertTrue(shader.contains("dashMagnifierLook"))
        listOf(
            "uniform float uDashFactor", "uniform float uDashVertical",
            "uniform float uDashHorizontal", "uniform float uDashBlur"
        ).forEach { assertTrue("Missing $it", shader.contains(it)) }
        val entry = EffectStack.catalog.firstOrNull { it.id == id }
        assertTrue(entry != null)
        assertEquals(EffectStack.GROUP_LENS, entry!!.group)
    }

    @Test
    fun manualControlsDefaultValidateAndSurviveLegacyJson() {
        val legacy = WorkspaceEffect(WorkspaceEffectPresets.DASH_MAGNIFIER, 0L, 3_000L)
        assertEquals(0.5f, legacy.dashFactor, 0f)
        assertEquals(0.5f, legacy.dashVertical, 0f)
        assertEquals(0.5f, legacy.dashHorizontal, 0f)
        assertEquals(0.35f, legacy.dashBlur, 0f)
        assertTrue(legacy.hasValidParameters(20_000L))
        assertFalse(legacy.copy(dashFactor = 1.5f).hasValidParameters())
        assertFalse(legacy.copy(dashVertical = Float.NaN).hasValidParameters())
        assertFalse(legacy.copy(dashHorizontal = -0.1f).hasValidParameters())
        assertFalse(legacy.copy(dashBlur = Float.POSITIVE_INFINITY).hasValidParameters())

        // A row saved before the dash fields existed deserialises to defaults.
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<WorkspaceEffect>(
            """{"id":"dash_magnifier","startMs":1000,"endMs":4000}"""
        )
        assertEquals(0.5f, decoded.dashFactor, 0f)
        assertEquals(0.35f, decoded.dashBlur, 0f)
        assertTrue(decoded.hasValidParameters(20_000L))

        val reset = DashMagnifier.withDefaults(
            legacy.copy(dashFactor = 0.9f, dashVertical = 0.1f, startMs = 5_000L)
        )
        assertEquals(0.5f, reset.dashFactor, 0f)
        assertEquals(0.5f, reset.dashVertical, 0f)
        assertEquals(5_000L, reset.startMs)
    }

    @Test
    fun newSegmentLandsAtPlayheadForAFewSecondsNeverForcedFullClip() {
        val clip = clip()
        // Mid-clip playhead: 3s segment starting at the playhead.
        assertEquals(8_000L to 11_000L, DashMagnifier.rangeAtPlayhead(clip, 8_000L))
        // Before the trim: clamped to trim start.
        assertEquals(2_000L to 5_000L, DashMagnifier.rangeAtPlayhead(clip, 0L))
        // Near the end: slides back, keeps its 3s length.
        assertEquals(15_000L to 18_000L, DashMagnifier.rangeAtPlayhead(clip, 17_500L))
        // Short clip: whole trimmed span, still a valid segment.
        val short = clip(durationMs = 2_000L, trimStartMs = 0L, trimEndMs = 2_000L)
        assertEquals(0L to 2_000L, DashMagnifier.rangeAtPlayhead(short, 500L))

        val effect = DashMagnifier.newEffectAtPlayhead(clip, 8_000L)
        assertTrue(DashMagnifier.isDash(effect))
        assertTrue(effect.enabled)
        assertEquals(1f, effect.intensity, 0f)
        assertTrue(effect.hasValidParameters(clip.durationMs))
        assertTrue(effect.isActiveAtSourceTime(8_000L))
        assertFalse(effect.isActiveAtSourceTime(11_000L))
    }

    @Test
    fun segmentsProjectOntoProjectTimelineThroughSpeedAndTrim() {
        val dash = WorkspaceEffect(
            WorkspaceEffectPresets.DASH_MAGNIFIER, startMs = 4_000L, endMs = 7_000L
        )
        val other = WorkspaceEffect(WorkspaceEffectPresets.MONO, 0L, 20_000L)
        val first = clip(id = "a", effects = listOf(other, dash))
        // Second clip at 2x speed: 16s source span plays in 8s.
        val secondDash = dash.copy(startMs = 2_000L, endMs = 6_000L)
        val second = clip(id = "b", speedMultiplier = 2f, effects = listOf(secondDash))
        val segments = DashMagnifier.segments(listOf(first, second))
        assertEquals(2, segments.size)
        // Clip a: trim starts at 2s source = 0 project; dash 4-7s source
        // is 2-5s into the trimmed clip.
        assertEquals("a", segments[0].clipId)
        assertEquals(1, segments[0].effectIndex)
        assertEquals(2_000L, segments[0].projectStartMs)
        assertEquals(5_000L, segments[0].projectEndMs)
        // Clip b starts at 16s project; dash covers trim start..+4s source
        // = 2s of project time at 2x.
        assertEquals("b", segments[1].clipId)
        assertEquals(16_000L, segments[1].projectStartMs)
        assertEquals(18_000L, segments[1].projectEndMs)

        // A dash row trimmed completely out of the clip shows no segment.
        val hidden = clip(
            id = "c",
            effects = listOf(dash.copy(startMs = 0L, endMs = 1_000L))
        )
        assertTrue(DashMagnifier.segments(listOf(hidden)).isEmpty())
    }

    @Test
    fun laneTrimAndMoveClampInsideClipTrim() {
        val clip = clip()
        val effect = WorkspaceEffect(
            WorkspaceEffectPresets.DASH_MAGNIFIER, startMs = 8_000L, endMs = 11_000L
        )
        // Trim past both edges clamps to the trim bounds.
        assertEquals(2_000L to 18_000L, DashMagnifier.clampRange(clip, -5_000L, 99_000L))
        // Inverted/too-short trims keep the minimum segment.
        val (start, end) = DashMagnifier.clampRange(clip, 10_000L, 10_050L)
        assertTrue(end - start >= DashMagnifier.MIN_SEGMENT_MS)
        // Move keeps length and clamps at the trim end.
        assertEquals(15_000L to 18_000L, DashMagnifier.movedRange(clip, effect, 99_000L))
        assertEquals(2_000L to 5_000L, DashMagnifier.movedRange(clip, effect, -99_000L))
        assertEquals(9_000L to 12_000L, DashMagnifier.movedRange(clip, effect, 1_000L))
    }
}

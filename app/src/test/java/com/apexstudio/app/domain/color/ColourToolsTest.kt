package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Panel wiring proof: every circular tool drives a real, distinct
 * parameter; tabs and one-tap tools match the panel's design; slider
 * set/reset behaviour is exact.
 */
class ColourToolsTest {

    @Test
    fun `tabs are presets filters adjust video quality`() {
        assertEquals(
            listOf("presets", "filters", "adjust", "video_quality"),
            ColourTools.tabIds
        )
    }

    @Test
    fun `video quality has the four free tools`() {
        assertEquals(
            listOf("auto_enhance", "enhance_quality", "reduce_noise", "auto_adjust"),
            ColourTools.videoQualityToolIds
        )
    }

    @Test
    fun `smart has auto adjust colour match colour correction`() {
        assertEquals(
            listOf("auto_adjust", "colour_match", "colour_correction"),
            ColourTools.smartToolIds
        )
    }

    @Test
    fun `every customize tool writes a distinct real parameter`() {
        val base = VideoAdjustments()
        val seen = mutableSetOf<VideoAdjustments>()
        ColourTools.customizeTools.forEach { tool ->
            val mid = (tool.range.start + tool.range.endInclusive) / 2f
            val probe = if (mid == tool.neutral) tool.range.endInclusive else mid
            val changed = tool.set(base, probe)
            assertTrue("${tool.id} did not change adjustments", changed != base)
            assertEquals(probe, tool.get(changed), 0.0001f)
            assertTrue("${tool.id} collides with another tool", seen.add(changed))
            assertTrue(tool.isModified(changed))
            assertFalse(tool.isModified(base))
        }
        // All grade parameters are reachable from Customize (incl. Quality-panel
        // additions: structure, curve, glow, border).
        assertEquals(25, ColourTools.customizeTools.size)
        assertEquals(
            ColourTools.customizeTools.size,
            ColourTools.customizeTools.map { it.id }.distinct().size
        )
    }

    @Test
    fun `slider values clamp to the declared range`() {
        ColourTools.customizeTools.forEach { tool ->
            val over = tool.set(VideoAdjustments(), tool.range.endInclusive + 100f)
            assertEquals(tool.range.endInclusive, tool.get(over), 0.0001f)
            val under = tool.set(VideoAdjustments(), tool.range.start - 100f)
            assertEquals(tool.range.start, tool.get(under), 0.0001f)
        }
    }

    @Test
    fun `per-tool reset returns exactly the neutral value`() {
        ColourTools.customizeTools.forEach { tool ->
            val changed = tool.set(VideoAdjustments(), tool.range.endInclusive)
            val reset = tool.reset(changed)
            assertEquals(tool.neutral, tool.get(reset), 0.0001f)
            assertFalse(tool.isModified(reset))
        }
    }

    @Test
    fun `denoise tool drives the denoise parameter`() {
        val denoise = ColourTools.byId("denoise")!!
        val out = denoise.set(VideoAdjustments(), 0.6f)
        assertEquals(0.6f, out.denoise, 0.0001f)
        assertEquals(0f, denoise.reset(out).denoise, 0.0001f)
    }

    @Test
    fun `overlay support matches the matrix grade path`() {
        // OverlayGrade composites a 4x5 matrix: only these render.
        val supported = ColourTools.customizeTools
            .filter { it.overlaySupported }.map { it.id }.toSet()
        assertEquals(
            setOf("brightness", "contrast", "saturation", "exposure", "temperature", "tint"),
            supported
        )
    }

    @Test
    fun `structure tool drives the structure parameter`() {
        val tool = ColourTools.byId("structure")!!
        val out = tool.set(VideoAdjustments(), 0.7f)
        assertEquals(0.7f, out.structure, 0.0001f)
        assertEquals(0f, tool.reset(out).structure, 0.0001f)
    }

    @Test
    fun `curve tool drives the curve parameter`() {
        val tool = ColourTools.byId("curve")!!
        val out = tool.set(VideoAdjustments(), -0.5f)
        assertEquals(-0.5f, out.curve, 0.0001f)
        assertEquals(0f, tool.reset(out).curve, 0.0001f)
    }

    @Test
    fun `glow tool drives the glow parameter`() {
        val tool = ColourTools.byId("glow")!!
        val out = tool.set(VideoAdjustments(), 0.6f)
        assertEquals(0.6f, out.glow, 0.0001f)
        assertEquals(0f, tool.reset(out).glow, 0.0001f)
    }

    @Test
    fun `border tool drives the border parameter`() {
        val tool = ColourTools.byId("border")!!
        val out = tool.set(VideoAdjustments(), 0.8f)
        assertEquals(0.8f, out.border, 0.0001f)
        assertEquals(0f, tool.reset(out).border, 0.0001f)
    }

    @Test
    fun `quality tools are not overlay supported`() {
        listOf("structure", "curve", "glow", "border").forEach { id ->
            assertFalse("${id} should not be overlay supported", ColourTools.byId(id)!!.overlaySupported)
        }
    }
}

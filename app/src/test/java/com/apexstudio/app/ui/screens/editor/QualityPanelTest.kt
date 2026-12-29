package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.domain.color.ColourTools
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.model.mergeVideoAdjustments
import com.apexstudio.app.domain.model.toVideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests for the Quality panel (Koloro/Wink style) data model. */
class QualityPanelTest {

    // ---------- VideoAdjustments new fields ----------

    @Test
    fun `video adjustments default to neutral for quality fields`() {
        val a = VideoAdjustments()
        assertEquals(0f, a.structure, 0.0001f)
        assertEquals(0f, a.curve, 0.0001f)
        assertEquals(0f, a.glow, 0.0001f)
        assertEquals(0f, a.border, 0.0001f)
        assertTrue(a.isDefault)
    }

    @Test
    fun `video adjustments structure curve glow border are written and read back`() {
        val base = VideoAdjustments()
        val changed = base.copy(structure = 0.7f, curve = -0.4f, glow = 0.6f, border = 0.8f)
        assertEquals(0.7f, changed.structure, 0.0001f)
        assertEquals(-0.4f, changed.curve, 0.0001f)
        assertEquals(0.6f, changed.glow, 0.0001f)
        assertEquals(0.8f, changed.border, 0.0001f)
        assertFalse(changed.isDefault)
    }

    @Test
    fun `video adjustments hasNonMatrixAdjustments includes quality fields`() {
        assertFalse(VideoAdjustments().hasNonMatrixAdjustments)
        assertTrue(VideoAdjustments(structure = 0.5f).hasNonMatrixAdjustments)
        assertTrue(VideoAdjustments(curve = -0.3f).hasNonMatrixAdjustments)
        assertTrue(VideoAdjustments(glow = 0.4f).hasNonMatrixAdjustments)
        assertTrue(VideoAdjustments(border = 0.9f).hasNonMatrixAdjustments)
    }

    // ---------- ColourTools quality entries ----------

    @Test
    fun `colour tools include quality-panel additions`() {
        assertEquals("Structure", ColourTools.byId("structure")!!.label)
        assertEquals("Curve", ColourTools.byId("curve")!!.label)
        assertEquals("Glow", ColourTools.byId("glow")!!.label)
        assertEquals("Border", ColourTools.byId("border")!!.label)
    }

    @Test
    fun `quality tools write distinct real parameters`() {
        val base = VideoAdjustments()
        listOf(
            "structure" to { a: VideoAdjustments -> a.structure },
            "curve" to { a: VideoAdjustments -> a.curve },
            "glow" to { a: VideoAdjustments -> a.glow },
            "border" to { a: VideoAdjustments -> a.border }
        ).forEach { (id, getter) ->
            val tool = ColourTools.byId(id)!!
            val changed = tool.set(base, 0.5f)
            assertEquals(0.5f, getter(changed), 0.0001f)
            assertTrue(tool.isModified(changed))
            assertFalse(tool.isModified(base))
        }
    }

    @Test
    fun `quality tools are not overlay supported`() {
        listOf("structure", "curve", "glow", "border").forEach { id ->
            assertFalse("${id} should not be overlay supported", ColourTools.byId(id)!!.overlaySupported)
        }
    }

    // ---------- GpuFilterConfig round-trip (preview == export) ----------

    @Test
    fun `gpu filter config carries quality fields to video adjustments`() {
        val config = GpuFilterConfig(
            structure = 0.6f,
            curve = -0.2f,
            glow = 0.4f,
            border = 0.9f
        )
        val adjustments = config.toVideoAdjustments()
        assertEquals(0.6f, adjustments.structure, 0.0001f)
        assertEquals(-0.2f, adjustments.curve, 0.0001f)
        assertEquals(0.4f, adjustments.glow, 0.0001f)
        assertEquals(0.9f, adjustments.border, 0.0001f)
    }

    @Test
    fun `gpu filter config merges video adjustments back preserving quality fields`() {
        val config = GpuFilterConfig()
        val updated = VideoAdjustments(structure = 0.7f, curve = -0.3f, glow = 0.5f, border = 0.6f)
        val merged = config.mergeVideoAdjustments(updated)
        assertEquals(0.7f, merged.structure, 0.0001f)
        assertEquals(-0.3f, merged.curve, 0.0001f)
        assertEquals(0.5f, merged.glow, 0.0001f)
        assertEquals(0.6f, merged.border, 0.0001f)
    }

    @Test
    fun `gpu filter config isDefault reflects quality fields`() {
        assertTrue(GpuFilterConfig().isDefault)
        assertFalse(GpuFilterConfig(structure = 0.1f).isDefault)
        assertFalse(GpuFilterConfig(curve = 0.1f).isDefault)
        assertFalse(GpuFilterConfig(glow = 0.1f).isDefault)
        assertFalse(GpuFilterConfig(border = 0.1f).isDefault)
    }
}

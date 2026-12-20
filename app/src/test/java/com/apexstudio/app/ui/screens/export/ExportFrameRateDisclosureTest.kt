package com.apexstudio.app.ui.screens.export

import org.junit.Assert.assertEquals
import org.junit.Test

class ExportFrameRateDisclosureTest {
    @Test
    fun `60 fps copy is plain and simple`() {
        assertEquals(
            "Smooth video.",
            exportFrameRateDisclosure(60)
        )
    }

    @Test
    fun `other rates use plain copy`() {
        assertEquals(
            "Standard video.",
            exportFrameRateDisclosure(30)
        )
    }

    @Test
    fun `ultra smooth copy is plain`() {
        assertEquals(
            "Extra smooth video.",
            exportFrameRateDisclosure(60, ultraSmooth = true)
        )
        assertEquals(
            "Standard video.",
            exportFrameRateDisclosure(30, ultraSmooth = true)
        )
    }

    @Test
    fun `frame rate options keep high rates for selected clips but omit them for whole projects`() {
        assertEquals(listOf(24, 30, 60, 90, 120), exportFrameRateOptionsForScope(wholeProject = false))
        assertEquals(listOf(24, 30, 60, 90, 120), exportFrameRateOptionsForScope(wholeProject = true))
    }

    @Test
    fun `export defaults to whole timeline when it is longer than the selected clip`() {
        // Prince: 23s project, 15s selected clip, export 15s hua.
        assertEquals(true, defaultWholeProjectExport(1, 23_000L, 15_000L, false))
        assertEquals(true, defaultWholeProjectExport(3, 23_000L, 15_000L, false))
        // Ek clip, koi tail nahi: selected clip hi theek hai.
        assertEquals(false, defaultWholeProjectExport(1, 15_000L, 15_000L, false))
        // Whole blocked (overlay/AR): selected clip, features na giren.
        assertEquals(false, defaultWholeProjectExport(3, 23_000L, 15_000L, true))
        assertEquals(false, defaultWholeProjectExport(0, 0L, 0L, false))
    }

    @Test
    fun `unsupported stored project rate falls back to 60 without changing selected clip support`() {
        assertEquals(90, exportFrameRateForScope(90, wholeProject = true))
        assertEquals(120, exportFrameRateForScope(120, wholeProject = true))
        assertEquals(60, exportFrameRateForScope(60, wholeProject = true))
        assertEquals(120, exportFrameRateForScope(120, wholeProject = false))
    }
}

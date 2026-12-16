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
    fun `unsupported stored project rate falls back to 60 without changing selected clip support`() {
        assertEquals(90, exportFrameRateForScope(90, wholeProject = true))
        assertEquals(120, exportFrameRateForScope(120, wholeProject = true))
        assertEquals(60, exportFrameRateForScope(60, wholeProject = true))
        assertEquals(120, exportFrameRateForScope(120, wholeProject = false))
    }
}

package com.apexstudio.app.data.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrduFontRegistryTest {

    @Test
    fun `urdu nastaliq and naskh entries appear in font catalogue under Urdu RTL category`() {
        val nastaliq = TextFontRegistry.find("urdu_nastaliq")
        val naskh = TextFontRegistry.find("urdu_naskh")
        assertNotNull(nastaliq)
        assertNotNull(naskh)
        assertEquals("Urdu / RTL", nastaliq!!.category)
        assertEquals("Urdu / RTL", naskh!!.category)
    }

    @Test
    fun `isUrduFontKey and systemFamilyCandidatesFor resolve expected order`() {
        assertTrue(TextFontRegistry.isUrduFontKey("urdu_nastaliq"))
        assertTrue(TextFontRegistry.isUrduFontKey("URDU_NASKH"))
        assertTrue(TextFontRegistry.isUrduFontKey("nastaliq"))
        assertFalse(TextFontRegistry.isUrduFontKey("poppins"))

        val nastaliqCandidates = TextFontRegistry.systemFamilyCandidatesFor("urdu_nastaliq")
        assertEquals("Noto Nastaliq Urdu", nastaliqCandidates.first())
        assertTrue(nastaliqCandidates.contains("Noto Naskh Arabic"))

        val naskhCandidates = TextFontRegistry.systemFamilyCandidatesFor("urdu_naskh")
        assertEquals("Noto Naskh Arabic", naskhCandidates.first())
        assertTrue(TextFontRegistry.systemFamilyCandidatesFor("poppins").isEmpty())
    }
}

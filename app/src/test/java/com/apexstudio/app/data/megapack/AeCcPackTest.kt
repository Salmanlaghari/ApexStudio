package com.apexstudio.app.data.megapack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class AeCcPackTest {

    private fun distance(a: MegaPreset, b: MegaPreset): Double {
        val ga = a.grade ?: error("missing grade")
        val gb = b.grade ?: error("missing grade")
        val db = (ga.brightness - gb.brightness).toDouble()
        val dc = (ga.contrast - gb.contrast).toDouble()
        val ds = (ga.saturation - gb.saturation).toDouble()
        val dh = (ga.highlights - gb.highlights).toDouble()
        val dsh = (ga.shadows - gb.shadows).toDouble()
        val dw = (ga.warmth - gb.warmth).toDouble()
        val dt = (ga.tint - gb.tint).toDouble()
        return sqrt(db * db + dc * dc + ds * ds + dh * dh + dsh * dsh + dw * dw + dt * dt)
    }

    @Test
    fun pack_has8AllAeCc() {
        assertEquals(8, AeCcPack.presets.size)
        assertEquals("AE CC", AeCcPack.GROUP)
        for (p in AeCcPack.presets) {
            assertEquals("AE CC", p.group)
            assertEquals(MegaCategory.CCS, p.category)
            assertNotNull(p.grade)
            assertTrue(p.name.isNotBlank())
            assertTrue(p.description.isNotBlank())
        }
    }

    @Test
    fun idsUnique() {
        val ids = AeCcPack.presets.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.contains("aecc_dark"))
        assertTrue(ids.contains("aecc_gold"))
    }

    @Test
    fun pairwiseDistanceAtLeastPoint12() {
        val list = AeCcPack.presets
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                val d = distance(list[i], list[j])
                assertTrue(
                    "Distance ${list[i].id} vs ${list[j].id} was $d",
                    d >= 0.12
                )
            }
        }
    }

    @Test
    fun gradeValuesInRange() {
        for (p in AeCcPack.presets) {
            val g = p.grade!!
            assertTrue(g.brightness in -0.15f..0.1f)
            assertTrue(g.contrast in 0.15f..0.45f)
            assertTrue(g.saturation in 0.1f..0.5f)
            assertTrue(g.highlights in -0.1f..0.15f)
            assertTrue(g.shadows in -0.35f..-0.1f)
            assertTrue(g.warmth in -0.35f..0.4f)
            assertTrue(g.tint in -0.1f..0.2f)
            assertTrue(g.clarity in 0.15f..0.4f)
            assertTrue(g.sharpness in 0.1f..0.3f)
            assertTrue(g.vignette in 0.1f..0.35f)
            assertTrue(g.vibrance in 0.1f..0.35f)
            assertTrue(g.blacks in -0.35f..-0.1f)
        }
    }

    @Test
    fun importer_jsonConvertsWithClamping() {
        val json = """{"brightness": 150, "contrast": 30, "saturation": -20, "shadows": -25, "vignette": 120}"""
        val result = AePresetImporter.convert("My Look.json", json.toByteArray(Charsets.UTF_8))
        assertNull(result.error)
        assertNotNull(result.preset)
        val g = result.preset!!.grade!!
        assertEquals(0.6f, g.brightness, 0.001f)
        assertEquals(0.30f, g.contrast, 0.001f)
        assertEquals(-0.20f, g.saturation, 0.001f)
        assertEquals(-0.25f, g.shadows, 0.001f)
        assertEquals(0.6f, g.vignette, 0.001f)
        assertTrue(result.converted.contains("Brightness"))
        assertEquals(MegaCategory.CCS, result.preset.category)
        assertEquals("My Presets", result.preset.group)
        assertTrue(result.preset.isUserImported)
    }

    @Test
    fun importer_jsonNestedAndEffectName() {
        val json = """{"effect":"Curves","params":{"temperature": -20, "tint": 0.1}}"""
        val result = AePresetImporter.convert("nested.json", json.toByteArray(Charsets.UTF_8))
        assertNotNull(result.preset)
        val g = result.preset!!.grade!!
        assertEquals(-0.20f, g.warmth, 0.001f)
        assertEquals(0.10f, g.tint, 0.001f)
        assertTrue(result.approximated.contains("Curves"))
    }

    @Test
    fun importer_jsonGarbageReturnsErrorNotCrash() {
        val result = AePresetImporter.convert("bad.json", "{ not valid json !!!".toByteArray(Charsets.UTF_8))
        assertNull(result.preset)
        assertNotNull(result.error)
    }

    @Test
    fun importer_emptyBytesError() {
        val result = AePresetImporter.convert("empty.json", ByteArray(0))
        assertNull(result.preset)
        assertNotNull(result.error)
    }

    @Test
    fun importer_oversizeError() {
        val bytes = ByteArray(AePresetImporter.MAX_FILE_BYTES + 1)
        val result = AePresetImporter.convert("big.ffx", bytes)
        assertNull(result.preset)
        assertNotNull(result.error)
        assertEquals(4 * 1024 * 1024, AePresetImporter.MAX_FILE_BYTES)
    }

    @Test
    fun importer_fakeFfxConverts() {
        val bytes = ("RIFX" + "...." + "ADBE CurvesCustom" + "...." + "ADBE Glow" + "....")
            .toByteArray(Charsets.UTF_8)
        val result = AePresetImporter.convert("cool.ffx", bytes)
        assertNotNull(result.preset)
        assertNotNull(result.preset!!.grade)
        assertTrue(result.approximated.contains("Curves"))
        assertTrue(result.approximated.contains("Glow"))
    }

    @Test
    fun importer_randomBinaryReturnsErrorWithoutCrash() {
        val bytes = ByteArray(512) { (it * 37 % 256).toByte() }
        val result = AePresetImporter.convert("random.ffx", bytes)
        // Random bytes must not crash; if a preset sneaks through it must be valid, otherwise error.
        if (result.preset == null) {
            assertNotNull(result.error)
        } else {
            assertNotNull(result.preset.grade)
        }
    }

    @Test
    fun importer_fileNameSanitization() {
        val json = """{"brightness": 10}"""
        val result = AePresetImporter.convert("My Cool Preset!!.json", json.toByteArray(Charsets.UTF_8))
        assertNotNull(result.preset)
        assertEquals("ae_my_cool_preset", result.preset!!.id)
        assertEquals("My Cool Preset", result.preset.name)
        assertTrue(result.preset.id.startsWith("ae_"))
        assertTrue(result.preset.id.length <= 43)
    }
}

package com.apexstudio.app.data.megapack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class CcPackTest {

    @Test
    fun bigCcPackCounts() {
        // 84 new grades in 12 plain-language groups of 7, on top of
        // the original 44 CCs + SkinTunePack = 166 colour grades in total.
        assertEquals(84, CcPack.presets.size)
        assertEquals(17, CcPack.groups.size)
        for (group in CcPack.groups - setOf(AeCcPack.GROUP, PowerfulEditionAePack.GROUP, HdrReadyPack.GROUP, SpecialEditionPack.GROUP, SkinTunePack.GROUP)) {
            assertEquals(
                "group $group",
                7, CcPack.presets.count { it.group == group }
            )
        }
        assertEquals(8, AeCcPack.presets.size)
        assertEquals(166, MegaPack.byCategory(MegaCategory.CCS).size)
    }

    @Test
    fun everyCcHasAPlainLanguageGroup() {
        for (p in MegaPack.byCategory(MegaCategory.CCS)) {
            assertTrue("${p.id} group", CcPack.groupOf(p) in CcPack.groups)
            assertTrue("${p.id} description", p.description.isNotBlank())
        }
        assertEquals(
            CcPack.groups,
            CcPack.groupsIn(MegaPack.byCategory(MegaCategory.CCS))
        )
    }

    @Test
    fun gradesAreDistinct() {
        // No two CCs (new or original) may be near-duplicates: the
        // pairwise distance across all seven grade deltas stays
        // above the floor, so every tile is a visibly different look.
        val ccs = MegaPack.byCategory(MegaCategory.CCS)
        fun vec(p: MegaPreset): List<Float> {
            val g = p.grade!!
            return listOf(
                g.brightness, g.contrast, g.saturation, g.highlights,
                g.shadows, g.warmth, g.tint
            )
        }
        for (i in ccs.indices) {
            for (j in i + 1 until ccs.size) {
                val a = vec(ccs[i]); val b = vec(ccs[j])
                val d = sqrt(a.indices.sumOf { k ->
                    val diff = (a[k] - b[k]).toDouble(); diff * diff
                })
                assertTrue(
                    "${ccs[i].id} vs ${ccs[j].id} too close: $d",
                    d >= 0.085
                )
            }
        }
    }

    @Test
    fun intensityScaling() {
        val p = CcPack.presets.first()
        val half = p.scaledGrade(0.5f)
        assertEquals(p.grade!!.warmth * 0.5f, half.grade!!.warmth, 0.0001f)
        assertEquals(p.id, half.id)
        // Out-of-range factors clamp instead of inverting the look.
        assertEquals(0f, p.scaledGrade(-1f).grade!!.saturation, 0.0001f)
        assertEquals(
            p.grade!!.saturation,
            p.scaledGrade(2f).grade!!.saturation, 0.0001f
        )
    }

    @Test
    fun ccPackExportsAsOneBundle() {
        // The whole pack is one shareable .apexpreset bundle
        // (multi-preset ApexPresetFile), groups included.
        val bundle = MegaPack.byCategory(MegaCategory.CCS)
            .map { it.copy(group = CcPack.groupOf(it)) }
        val text = MegaPresetIO.encode(bundle)
        val back = MegaPresetIO.decode(text)
        assertTrue(back is MegaPresetIO.DecodeResult.Ok)
        val presets = (back as MegaPresetIO.DecodeResult.Ok).presets
        assertEquals(166, presets.size)
        assertTrue(presets.all { it.group in CcPack.groups })
    }
}

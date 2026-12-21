package com.apexstudio.app.data.premium

import com.apexstudio.app.data.template.ApexTemplateCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexPremiumIntegrityTest {

    @Test
    fun `512 unique templates 16 styles 3 exact durations`() {
        val r = ApexPremiumCatalog.loadFromCode()
        assertTrue(r.errors.joinToString("\n"), r.ok)
        assertEquals(512, r.templates.size)
        assertEquals(512, r.templates.map { it.id }.toSet().size)
        assertEquals(16, r.templates.map { it.styleId }.toSet().size)
        assertEquals(setOf(10_000L, 15_000L, 30_000L), r.templates.map { it.durationMs }.toSet())
        r.templates.groupBy { it.styleId }.forEach { (k, list) ->
            assertEquals("$k count", 32, list.size)
            assertEquals("$k durations", 3, list.map { it.durationMs }.toSet().size)
        }
        r.templates.forEach { t ->
            assertEquals(t.id, t.durationMs, t.slotDurationMs)
            assertEquals(t.id, t.durationMs, t.musicTrack.loopToDurationMs)
            assertTrue(t.id, t.slotCount in 4..ApexPremiumCatalog.MAX_SLOTS)
        }
    }

    @Test
    fun `adapter templates pass the proven catalog validator`() {
        val adapted = ApexPremiumAdapter.loadAsApexTemplates()
        assertTrue(adapted.errors.joinToString("\n"), adapted.ok)
        assertEquals(512, adapted.templates.size)
        adapted.templates.forEach { t ->
            val reasons = ApexTemplateCatalog.reasonsFor(t)
            assertTrue("${t.id}: $reasons", reasons.isEmpty())
            assertEquals(t.id, t.totalDurationMs, t.musicTrack.durationMs)
        }
        // Gallery/HomeScreen entry point resolves premium ids.
        val loaded = ApexTemplateCatalog.loadFromCode()
        assertTrue(loaded.ok)
        assertEquals(512, loaded.templates.size)
        assertEquals(loaded.templates.first(),
            ApexTemplateCatalog.byId(loaded.templates, loaded.templates.first().id))
        assertNull(ApexTemplateCatalog.byId(loaded.templates, "tpl_cinematic_01"))
    }

    @Test
    fun `music loop produces exact 10s 15s 30s frame counts`() {
        val baseFrames = 44_100 * 16
        val pcm = ShortArray(baseFrames * 2) { i -> (i % 4096).toShort() }
        for (d in listOf(10_000L, 15_000L, 30_000L)) {
            val expected = (d * 44_100 / 1000L).toInt()
            val looped = ApexPremiumMusic.loopWithCrossfade(pcm, expected)
            assertEquals("frames for ${d}ms", expected * 2, looped.size)
            assertEquals(ApexPremiumMusic.expectedFileBytes(d), 44L + expected * 4L)
        }
    }
}

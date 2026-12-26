package com.apexstudio.app.data.magic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
class MagicStudioDesignTest {
    @Test
    fun defaultDesignIsTable() {
        assertEquals(MagicStudioDesign.TABLE, MagicStudioDesign.fromStoredValue(null))
        assertEquals(MagicStudioDesign.TABLE, MagicStudioDesign.fromStoredValue("garbage"))
    }

    @Test
    fun roundTripStoredValue() {
        for (d in MagicStudioDesign.entries) {
            assertEquals(d, MagicStudioDesign.fromStoredValue(d.storedValue))
        }
    }

    @Test
    fun bothDesignsExposeSameGradeList() {
        // Both presentations render MagicEnhanceCatalog.presets; sanity check non-empty & unique.
        val ids = MagicEnhanceCatalog.presets.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(MagicEnhanceCatalog.presets.isNotEmpty())
    }
}
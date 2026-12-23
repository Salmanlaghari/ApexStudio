package com.apexstudio.app.data.export

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportFileNamesTest {
    @Test
    fun twoExportsProduceDifferentNames() {
        val first = ExportFileNames.projectExport(105118L, 1000L)
        val second = ExportFileNames.projectExport(105118L, 2000L)
        assertNotEquals(first, second)
        assertTrue(second.contains("105118"))
    }

    @Test
    fun deterministicForSameInputs() {
        val a = ExportFileNames.projectExport(105118L, 5000L)
        val b = ExportFileNames.projectExport(105118L, 5000L)
        org.junit.Assert.assertEquals(a, b)
    }
}

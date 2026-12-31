package com.apexstudio.app.data.template

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexOriginalTemplatesTest {

    @Test
    fun testOriginalTenTemplatesAreValid() {
        val templates = ApexOriginalTemplates.originalTen
        assertEquals(10, templates.size)
        assertEquals(10, templates.map { it.id }.toSet().size)
        templates.forEach { template ->
            assertNotNull(template.id)
            assertNotNull(template.name)
            assertTrue(template.clipSlots.isNotEmpty())
            assertNotNull(template.musicTrack)
            assertNotNull(template.themeBackground)
            assertNotNull(template.textStyle)
            val reasons = ApexTemplateCatalog.reasonsFor(template)
            assertTrue("${template.id} failed template validation: $reasons", reasons.isEmpty())
        }
    }

    @Test
    fun allOriginalTenMatchesCatalogAccessor() {
        assertEquals(ApexOriginalTemplates.originalTen, ApexTemplateCatalog.allOriginalTen())
    }
}

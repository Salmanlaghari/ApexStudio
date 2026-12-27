package com.apexstudio.app.ui.screens.export

import androidx.compose.ui.graphics.Color
import com.apexstudio.app.ui.screens.editor.OverlayPropertiesDesignTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportReadyDesignTest {

    @Test
    fun estimatedProgressFractionClampsAndRespectsState() {
        assertEquals(0.58f, exportEstimatedProgressFraction(0f, isExporting = false, completed = false), 0.0001f)
        assertEquals(0f, exportEstimatedProgressFraction(-0.2f, isExporting = true, completed = false), 0.0001f)
        assertEquals(0.42f, exportEstimatedProgressFraction(0.42f, isExporting = true, completed = false), 0.0001f)
        assertEquals(1f, exportEstimatedProgressFraction(1.5f, isExporting = true, completed = false), 0.0001f)
        assertEquals(1f, exportEstimatedProgressFraction(0.2f, isExporting = false, completed = true), 0.0001f)
    }

    @Test
    fun estimatedSizeLabelFormatsValidAndMissingBytes() {
        assertEquals("Estimated size: Calculating…", exportEstimatedSizeLabel(null))
        assertEquals("Estimated size: Calculating…", exportEstimatedSizeLabel(0L))
        assertEquals("Estimated size: Calculating…", exportEstimatedSizeLabel(-100L))
        val formatted = exportEstimatedSizeLabel(128L * 1024L * 1024L)
        assertTrue("Expected formatted MB label, got: $formatted", formatted.startsWith("Estimated size: "))
        assertTrue("Expected non-calculating text, got: $formatted", !formatted.contains("Calculating"))
    }

    @Test
    fun designTokensMatchSlateNavyCyanSpecification() {
        assertEquals(Color(0xFF0E171D), ExportReadyDesignTokens.Bg)
        assertEquals(Color(0xFF131F26), ExportReadyDesignTokens.RowBg)
        assertEquals(Color(0xFF22323B), ExportReadyDesignTokens.Divider)
        assertEquals(Color(0xFF00E5DF), ExportReadyDesignTokens.Accent)
        assertEquals(Color(0xFF101B24), OverlayPropertiesDesignTokens.Surface)
        assertEquals(
            listOf(
                0xFF9C5CE6.toInt(),
                0xFF2DD4BF.toInt(),
                0xFF65C43F.toInt(),
                0xFFF58B28.toInt()
            ),
            OverlayPropertiesDesignTokens.QUICK_SWATCHES
        )
    }
}
